package org.fossify.mesh.rns

import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.msgpack.core.MessagePack
import org.msgpack.value.Value
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

class RnsLinkResourceManager(
    private val onResourceComplete: (ByteArray, RnsLink, ResourceMeta) -> Unit
) {
    companion object {
        private const val HASH_LEN = 32
        private const val RANDOM_HASH_SIZE = 4
        private const val MAP_HASH_LEN = 4
        private const val ADV_OVERHEAD = 134

        // Parts are requested in batches: the next batch only once the previous one is complete.
        private const val REQUEST_WINDOW = 32
        private const val REQUEST_WINDOW_MIN = 4

        // A batch without any progress for this long is requested again, after twice the time on each attempt.
        // Fast connections use a shorter delay, based on the longest wait for a part so far.
        private const val RETRY_DELAY_MS = 3_000L
        private const val RETRY_DELAY_MIN_MS = 500L
        private const val RETRY_DELAY_WAIT_FACTOR = 4L
        private const val RETRY_DELAY_MAX_MS = 30_000L
        private const val MAX_RETRIES = 8
        private const val MAX_ADVERTISEMENT_RETRIES = 4

        // Well above what a resource of MAX_EFFICIENT_SIZE needs. The count comes from the other device.
        private const val MAX_PARTS = 16_384
        private const val MAX_SEGMENTS = 1_024
        private const val MAX_EFFICIENT_SIZE = (1024 * 1024) - 1
        private const val STATE_TRIM_INTERVAL_MS = 30_000L
        private const val OUTGOING_TTL_MS = 10 * 60_000L
        private const val INCOMING_TTL_MS = 10 * 60_000L
        private const val SEGMENT_QUEUE_TTL_MS = 10 * 60_000L
        private const val SEGMENT_ASSEMBLY_TTL_MS = 10 * 60_000L

        // Hard bounds: large/segmented resources can hold many MB in memory. Keep the node from OOMing
        // if proofs never arrive or peers advertise lots of junk.
        private const val OUTGOING_LIMIT = 32
        private const val INCOMING_LIMIT = 32
        private const val SEGMENT_QUEUE_LIMIT = 8
        private const val INCOMING_SEGMENT_LIMIT = 8

        private fun hashmapMaxLen(link: RnsLink): Int {
            val max = floor((link.mdu - ADV_OVERHEAD).toDouble() / MAP_HASH_LEN.toDouble()).toInt()
            return max.coerceAtLeast(1)
        }

        private fun mapHash(randomHash: ByteArray, part: ByteArray): ByteArray {
            val full = RnsHash.sha256(part + randomHash)
            return full.copyOfRange(0, MAP_HASH_LEN)
        }
    }

    private data class OutgoingResource(
        val link: RnsLink,
        val linkId: String,
        val hash: ByteArray,
        val randomHash: ByteArray,
        val originalHash: ByteArray,
        val segmentIndex: Int,
        val totalSegments: Int,
        val split: Boolean,
        val hasMetadata: Boolean,
        val requestId: ByteArray?,
        val isRequest: Boolean,
        val isResponse: Boolean,
        val dataPlain: ByteArray,
        val encryptedData: ByteArray,
        val expectedProof: ByteArray,
        val mapHashes: List<ByteArray>,
        val parts: List<ByteArray>,
        val transferSize: Int,
        val totalSize: Int,
        val send: (Int, Int, ByteArray) -> Unit
    ) {
        @Volatile
        var lastActivityAt: Long = System.currentTimeMillis()

        @Volatile
        var wasRequested: Boolean = false
        var advertisementRetries: Int = 0
    }

    /** Its mutable state is only used while holding its lock, because parts can arrive on several interfaces at once. */
    private class IncomingResource(
        val link: RnsLink,
        val hash: ByteArray,
        val randomHash: ByteArray,
        val originalHash: ByteArray,
        val segmentIndex: Int,
        val totalSegments: Int,
        val requestId: ByteArray?,
        val isRequest: Boolean,
        val isResponse: Boolean,
        val totalParts: Int,
        val transferSize: Int,
        val totalSize: Int,
        val encrypted: Boolean,
        val compressed: Boolean,
        val split: Boolean,
        val hasMetadata: Boolean,
        val hashmapMaxLen: Int
    ) {
        val parts: Array<ByteArray?> = arrayOfNulls(totalParts)
        val hashmap: Array<ByteArray?> = arrayOfNulls(totalParts)
        var awaitingHashmap: Boolean = false

        /** Number of parts received without a gap, counted from the first one. */
        var completeCount: Int = 0

        /** End of the batch that has been requested, and the last part that was missing in it. */
        var requestedEnd: Int = 0
        var lastRequestedPart: Int = -1
        var window: Int = REQUEST_WINDOW
        var retries: Int = 0
        var isFinished: Boolean = false
        var send: ((Int, Int, ByteArray) -> Unit)? = null

        @Volatile
        var lastActivityAt: Long = System.currentTimeMillis()

        private var longestWaitMs: Long = -1L

        fun markActivity() {
            val now = System.currentTimeMillis()
            if (retries == 0) longestWaitMs = max(longestWaitMs, now - lastActivityAt)
            lastActivityAt = now
            retries = 0
        }

        /** Parts arrive in order, so once the last one is here, the others are either here too or lost. */
        fun isBatchDone(): Boolean {
            return completeCount >= requestedEnd || lastRequestedPart < 0 || parts[lastRequestedPart] != null
        }

        fun retryDelay(): Long {
            val delay = if (longestWaitMs < 0L) {
                RETRY_DELAY_MS
            } else {
                (longestWaitMs * RETRY_DELAY_WAIT_FACTOR).coerceIn(RETRY_DELAY_MIN_MS, RETRY_DELAY_MS)
            }
            return min(delay shl retries, RETRY_DELAY_MAX_MS)
        }
    }

    private val rng = SecureRandom()
    private val outgoing = ConcurrentHashMap<String, OutgoingResource>()
    private val incoming = ConcurrentHashMap<String, IncomingResource>()
    private val segmentQueues = ConcurrentHashMap<String, SegmentQueue>()
    private val incomingSegments = ConcurrentHashMap<String, SegmentAssembly>()
    @Volatile
    private var lastTrimAt = 0L

    data class ResourceMeta(
        val requestId: ByteArray?,
        val isRequest: Boolean,
        val isResponse: Boolean,
        val hasMetadata: Boolean
    )

    fun advertise(
        resourceData: ByteArray,
        link: RnsLink,
        requestId: ByteArray? = null,
        isResponse: Boolean = false,
        isRequest: Boolean = false,
        send: (Int, Int, ByteArray) -> Unit
    ): Boolean {
        maybeTrim()
        if (resourceData.size > MAX_EFFICIENT_SIZE) {
            return advertiseSegmented(resourceData, link, requestId, isResponse, isRequest, send)
        }
        val outgoingResource = createOutgoingResource(
            segmentData = resourceData,
            link = link,
            segmentIndex = 1,
            totalSegments = 1,
            originalHash = null,
            totalSize = resourceData.size,
            requestId = requestId,
            isRequest = isRequest,
            isResponse = isResponse,
            send = send
        ) ?: return false
        outgoing[RnsHex.encode(outgoingResource.hash)] = outgoingResource
        maybeTrim()
        val advPayload = buildAdvertisementPayload(outgoingResource, link, segment = 0)
        send(RnsPacket.DATA, RnsPacket.RESOURCE_ADV, advPayload)
        return true
    }

    fun handleAdvertisement(payload: ByteArray, link: RnsLink, send: (Int, Int, ByteArray) -> Unit) {
        maybeTrim()
        val adv = parseAdvertisement(payload) ?: return
        if (adv.totalParts !in 1..MAX_PARTS || adv.totalSegments !in 1..MAX_SEGMENTS) return
        val key = RnsHex.encode(adv.hash)
        val incomingResource = IncomingResource(
            link = link,
            hash = adv.hash,
            randomHash = adv.randomHash,
            originalHash = adv.originalHash,
            segmentIndex = adv.segmentIndex,
            totalSegments = adv.totalSegments,
            requestId = adv.requestId,
            isRequest = adv.isRequest,
            isResponse = adv.isResponse,
            totalParts = adv.totalParts,
            transferSize = adv.transferSize,
            totalSize = adv.totalSize,
            encrypted = adv.encrypted,
            compressed = adv.compressed,
            split = adv.split,
            hasMetadata = adv.hasMetadata,
            hashmapMaxLen = hashmapMaxLen(link)
        )
        if (incoming.putIfAbsent(key, incomingResource) != null) return
        maybeTrim()
        synchronized(incomingResource) {
            applyHashmapSegment(incomingResource, 0, adv.hashmapSegment)
            requestNextParts(incomingResource, send)
        }
    }

    fun handleRequest(payload: ByteArray, link: RnsLink, send: (Int, Int, ByteArray) -> Unit) {
        maybeTrim()
        val request = parseRequest(payload) ?: return
        val key = RnsHex.encode(request.hash)
        val resource = outgoing[key] ?: return
        resource.wasRequested = true
        markActivity(resource)
        val mapHashList = resource.mapHashes
        request.requestedHashes.forEach { requested ->
            val index = mapHashList.indexOfFirst { it.contentEquals(requested) }
            if (index >= 0) {
                val part = resource.parts[index]
                send(RnsPacket.DATA, RnsPacket.RESOURCE, part)
            }
        }
        if (request.wantsMoreHashmap && request.lastMapHash != null) {
            val index = mapHashList.indexOfFirst { it.contentEquals(request.lastMapHash) }
            if (index >= 0) {
                val maxLen = hashmapMaxLen(link)
                val segment = (index + 1) / maxLen
                val segmentBytes = buildHashmapSegment(mapHashList, segment, maxLen)
                val hmuPayload = buildHmuPayload(resource.hash, segment, segmentBytes)
                send(RnsPacket.DATA, RnsPacket.RESOURCE_HMU, hmuPayload)
            }
        }
    }

    fun handlePart(payload: ByteArray, link: RnsLink, send: (Int, Int, ByteArray) -> Unit) {
        maybeTrim()
        for ((key, resource) in incoming.entries) {
            if (!resource.link.linkId.contentEquals(link.linkId)) continue
            val partHash = mapHash(resource.randomHash, payload)
            val assembled = synchronized(resource) {
                val index = resource.hashmap.indices.firstOrNull {
                    resource.parts[it] == null && resource.hashmap[it]?.contentEquals(partHash) == true
                }
                if (index == null || resource.isFinished) {
                    null
                } else {
                    resource.parts[index] = payload
                    resource.markActivity()
                    while (resource.completeCount < resource.totalParts && resource.parts[resource.completeCount] != null) {
                        resource.completeCount++
                    }
                    if (resource.completeCount < resource.totalParts) {
                        if (resource.isBatchDone()) {
                            if (resource.completeCount >= resource.requestedEnd) {
                                resource.window = min(resource.window + 1, REQUEST_WINDOW)
                            }
                            requestNextParts(resource, send)
                        }
                        return
                    }
                    // Damaged data cannot be repaired, so the resource is dropped either way.
                    resource.isFinished = true
                    incoming.remove(key)
                    assemble(resource, link) ?: return
                }
            } ?: continue
            val sendProof = { send(RnsPacket.PROOF, RnsPacket.RESOURCE_PRF, resource.hash + assembled.proof) }
            sendProof()
            handleCompletedResource(resource, assembled.data, link, sendProof)
            return
        }
    }

    fun handleHmu(payload: ByteArray, link: RnsLink, send: (Int, Int, ByteArray) -> Unit) {
        maybeTrim()
        if (payload.size < HASH_LEN) return
        val hash = payload.copyOfRange(0, HASH_LEN)
        val key = RnsHex.encode(hash)
        val resource = incoming[key] ?: return
        val unpacker = MessagePack.newDefaultUnpacker(payload.copyOfRange(HASH_LEN, payload.size))
        val size = unpacker.unpackArrayHeader()
        if (size < 2) {
            unpacker.close()
            return
        }
        val segment = unpacker.unpackInt()
        val hashmapValue = unpacker.unpackValue()
        unpacker.close()
        val hashmapBytes = when {
            hashmapValue.isBinaryValue -> hashmapValue.asBinaryValue().asByteArray()
            else -> return
        }
        synchronized(resource) {
            if (segment < 0 || resource.isFinished || !resource.awaitingHashmap) return
            applyHashmapSegment(resource, segment, hashmapBytes)
            resource.awaitingHashmap = false
            resource.markActivity()
            if (resource.isBatchDone()) {
                requestNextParts(resource, send)
            }
        }
    }

    /** Asks again for what got lost. Call this regularly, every second or so. */
    fun retryStalledTransfers(now: Long = System.currentTimeMillis()) {
        incoming.forEach { (key, resource) ->
            synchronized(resource) {
                if (resource.isFinished || now - resource.lastActivityAt < resource.retryDelay()) return@forEach
                if (resource.retries >= MAX_RETRIES) {
                    resource.isFinished = true
                    incoming.remove(key)
                    return@forEach
                }
                resource.retries++
                resource.lastActivityAt = now
                resource.window = max(resource.window / 2, REQUEST_WINDOW_MIN)
                resource.awaitingHashmap = false
                resource.send?.let { requestNextParts(resource, it) }
            }
        }
        outgoing.values.forEach { resource ->
            // Once the receiver has answered, it is the one that asks again.
            if (resource.wasRequested || resource.advertisementRetries >= MAX_ADVERTISEMENT_RETRIES) return@forEach
            if (now - resource.lastActivityAt < RETRY_DELAY_MS shl resource.advertisementRetries) return@forEach
            resource.advertisementRetries++
            resource.lastActivityAt = now
            resource.send(RnsPacket.DATA, RnsPacket.RESOURCE_ADV, buildAdvertisementPayload(resource, resource.link, segment = 0))
        }
        incomingSegments.values.forEach { assembly ->
            // The sender starts the next segment when it gets the proof of the previous one, so that one may be lost.
            if (assembly.proofRetries >= MAX_RETRIES || now - assembly.lastActivityAt < RETRY_DELAY_MS shl assembly.proofRetries) return@forEach
            if (incoming.values.any { it.originalHash.contentEquals(assembly.originalHash) }) return@forEach
            assembly.proofRetries++
            assembly.lastActivityAt = now
            assembly.sendLastProof?.invoke()
        }
    }

    private fun markActivity(resource: OutgoingResource) {
        val now = System.currentTimeMillis()
        resource.lastActivityAt = now
        if (resource.split) {
            segmentQueues[RnsHex.encode(resource.originalHash)]?.lastActivityAt = now
        }
    }

    fun handleProof(payload: ByteArray, link: RnsLink, send: (Int, Int, ByteArray) -> Unit) {
        maybeTrim()
        if (payload.size < HASH_LEN * 2) return
        val hash = payload.copyOfRange(0, HASH_LEN)
        val proof = payload.copyOfRange(HASH_LEN, HASH_LEN * 2)
        val key = RnsHex.encode(hash)
        val resource = outgoing[key] ?: return
        if (proof.contentEquals(resource.expectedProof)) {
            outgoing.remove(key)
            maybeTrim()
            if (resource.totalSegments > 1 && resource.segmentIndex < resource.totalSegments) {
                val queue = segmentQueues[RnsHex.encode(resource.originalHash)] ?: return
                if (queue.nextIndex <= queue.segments.size) {
                    val segmentData = queue.segments[queue.nextIndex - 1]
                    val next = createOutgoingResource(
                        segmentData = segmentData,
                        link = resource.link,
                        segmentIndex = queue.nextIndex,
                        totalSegments = queue.segments.size,
                        originalHash = queue.originalHash,
                        totalSize = queue.totalSize,
                        requestId = queue.requestId,
                        isRequest = queue.isRequest,
                        isResponse = queue.isResponse,
                        send = send
                    ) ?: return
                    outgoing[RnsHex.encode(next.hash)] = next
                    maybeTrim()
                    val advPayload = buildAdvertisementPayload(next, resource.link, segment = 0)
                    queue.nextIndex += 1
                    send(RnsPacket.DATA, RnsPacket.RESOURCE_ADV, advPayload)
                } else {
                    segmentQueues.remove(RnsHex.encode(queue.originalHash))
                }
            }
        }
    }

    private data class AdvertisementData(
        val transferSize: Int,
        val totalSize: Int,
        val totalParts: Int,
        val hash: ByteArray,
        val randomHash: ByteArray,
        val originalHash: ByteArray,
        val hashmapSegment: ByteArray,
        val flags: Int,
        val segmentIndex: Int,
        val totalSegments: Int,
        val requestId: ByteArray?,
        val isRequest: Boolean,
        val isResponse: Boolean
    ) {
        val encrypted: Boolean get() = flags and 0x01 == 0x01
        val compressed: Boolean get() = flags and 0x02 == 0x02
        val split: Boolean get() = flags and 0x04 == 0x04
        val hasMetadata: Boolean get() = flags and 0x20 == 0x20
    }

    private data class RequestData(
        val hash: ByteArray,
        val wantsMoreHashmap: Boolean,
        val lastMapHash: ByteArray?,
        val requestedHashes: List<ByteArray>
    )

    private data class RandomizedData(val hashRandom: ByteArray, val dataWithRandom: ByteArray)

    private data class SegmentQueue(
        val originalHash: ByteArray,
        val segments: List<ByteArray>,
        val totalSize: Int,
        val requestId: ByteArray?,
        val isRequest: Boolean,
        val isResponse: Boolean,
        var nextIndex: Int
    ) {
        @Volatile
        var lastActivityAt: Long = System.currentTimeMillis()
    }

    private data class SegmentAssembly(
        val originalHash: ByteArray,
        val totalSegments: Int,
        val totalSize: Int,
        val meta: ResourceMeta,
        val segments: Array<ByteArray?> = arrayOfNulls(totalSegments),
        var receivedCount: Int = 0
    ) {
        @Volatile
        var lastActivityAt: Long = System.currentTimeMillis()

        @Volatile
        var sendLastProof: (() -> Unit)? = null
        var proofRetries: Int = 0
    }

    private fun maybeTrim(now: Long = System.currentTimeMillis()) {
        val overLimit = outgoing.size > OUTGOING_LIMIT ||
            incoming.size > INCOMING_LIMIT ||
            segmentQueues.size > SEGMENT_QUEUE_LIMIT ||
            incomingSegments.size > INCOMING_SEGMENT_LIMIT
        if (!overLimit && now - lastTrimAt < STATE_TRIM_INTERVAL_MS) return
        lastTrimAt = now

        // TTL-based eviction.
        run {
            val iterator = outgoing.entries.iterator()
            while (iterator.hasNext()) {
                val entry = iterator.next()
                if (now - entry.value.lastActivityAt > OUTGOING_TTL_MS) {
                    iterator.remove()
                }
            }
        }
        run {
            val iterator = incoming.entries.iterator()
            while (iterator.hasNext()) {
                val entry = iterator.next()
                if (now - entry.value.lastActivityAt > INCOMING_TTL_MS) {
                    iterator.remove()
                }
            }
        }
        run {
            val iterator = segmentQueues.entries.iterator()
            while (iterator.hasNext()) {
                val entry = iterator.next()
                if (now - entry.value.lastActivityAt > SEGMENT_QUEUE_TTL_MS) {
                    iterator.remove()
                }
            }
        }
        run {
            val iterator = incomingSegments.entries.iterator()
            while (iterator.hasNext()) {
                val entry = iterator.next()
                if (now - entry.value.lastActivityAt > SEGMENT_ASSEMBLY_TTL_MS) {
                    iterator.remove()
                }
            }
        }

        // Hard bounds: drop oldest entries if still over limit.
        dropOldest(outgoing, OUTGOING_LIMIT) { it.lastActivityAt }
        dropOldest(incoming, INCOMING_LIMIT) { it.lastActivityAt }
        dropOldest(segmentQueues, SEGMENT_QUEUE_LIMIT) { it.lastActivityAt }
        dropOldest(incomingSegments, INCOMING_SEGMENT_LIMIT) { it.lastActivityAt }
    }

    private fun <T : Any> dropOldest(items: ConcurrentHashMap<String, T>, limit: Int, lastActivityAt: (T) -> Long) {
        if (items.size <= limit) return
        // Read each time once: sorting fails when they change in between.
        items.entries.map { it.key to lastActivityAt(it.value) }
            .sortedBy { it.second }
            .take(items.size - limit)
            .forEach { items.remove(it.first) }
    }

    private fun addRandomPrefix(data: ByteArray): RandomizedData {
        val prefixRandom = ByteArray(RANDOM_HASH_SIZE).also { rng.nextBytes(it) }
        val hashRandom = ByteArray(RANDOM_HASH_SIZE).also { rng.nextBytes(it) }
        return RandomizedData(hashRandom = hashRandom, dataWithRandom = prefixRandom + data)
    }

    private fun splitParts(data: ByteArray, link: RnsLink): List<ByteArray> {
        val sdu = (link.mtu - RnsConstants.HEADER_MAX_SIZE - RnsConstants.IFAC_MIN_SIZE).coerceAtLeast(1)
        val parts = ArrayList<ByteArray>()
        var offset = 0
        while (offset < data.size) {
            val end = min(offset + sdu, data.size)
            parts.add(data.copyOfRange(offset, end))
            offset = end
        }
        return parts
    }

    private fun buildAdvertisementPayload(resource: OutgoingResource, link: RnsLink, segment: Int): ByteArray {
        val maxLen = hashmapMaxLen(link)
        val segmentBytes = buildHashmapSegment(resource.mapHashes, segment, maxLen)
        var flags = 0x01
        if (resource.split) {
            flags = flags or 0x04
        }
        if (resource.isRequest) {
            flags = flags or 0x08
        }
        if (resource.isResponse) {
            flags = flags or 0x10
        }
        if (resource.hasMetadata) {
            flags = flags or 0x20
        }
        val packer = MessagePack.newDefaultBufferPacker()
        packer.packMapHeader(11)
        packer.packString("t"); packer.packInt(resource.transferSize)
        packer.packString("d"); packer.packInt(resource.totalSize)
        packer.packString("n"); packer.packInt(resource.mapHashes.size)
        packer.packString("h"); packer.packBinaryHeader(resource.hash.size); packer.writePayload(resource.hash)
        packer.packString("r"); packer.packBinaryHeader(resource.randomHash.size); packer.writePayload(resource.randomHash)
        packer.packString("o"); packer.packBinaryHeader(resource.originalHash.size); packer.writePayload(resource.originalHash)
        packer.packString("i"); packer.packInt(resource.segmentIndex)
        packer.packString("l"); packer.packInt(resource.totalSegments)
        packer.packString("q")
        val requestId = resource.requestId
        if (requestId == null) {
            packer.packNil()
        } else {
            packer.packBinaryHeader(requestId.size)
            packer.writePayload(requestId)
        }
        packer.packString("f"); packer.packInt(flags)
        packer.packString("m"); packer.packBinaryHeader(segmentBytes.size); packer.writePayload(segmentBytes)
        packer.close()
        return packer.toByteArray()
    }

    private fun parseAdvertisement(payload: ByteArray): AdvertisementData? {
        return try {
            val unpacker = MessagePack.newDefaultUnpacker(payload)
            val mapSize = unpacker.unpackMapHeader()
            val entries = HashMap<String, Value>(mapSize)
            repeat(mapSize) {
                val key = unpacker.unpackString()
                val value = unpacker.unpackValue()
                entries[key] = value
            }
            unpacker.close()

            val transferSize = entries["t"]?.asIntegerValue()?.toInt() ?: return null
            val totalSize = entries["d"]?.asIntegerValue()?.toInt() ?: return null
            val totalParts = entries["n"]?.asIntegerValue()?.toInt() ?: return null
            val hash = entries["h"]?.asBinaryValue()?.asByteArray() ?: return null
            val randomHash = entries["r"]?.asBinaryValue()?.asByteArray() ?: return null
            val originalHash = entries["o"]?.asBinaryValue()?.asByteArray() ?: hash
            val segmentIndex = entries["i"]?.asIntegerValue()?.toInt() ?: 1
            val totalSegments = entries["l"]?.asIntegerValue()?.toInt() ?: 1
            val flags = entries["f"]?.asIntegerValue()?.toInt() ?: 0
            val requestValue = entries["q"]
            val requestId = when {
                requestValue == null || requestValue.isNilValue -> null
                requestValue.isBinaryValue -> requestValue.asBinaryValue().asByteArray()
                else -> null
            }
            val isRequest = flags and 0x08 == 0x08
            val isResponse = flags and 0x10 == 0x10
            val hashmapSegment = entries["m"]?.asBinaryValue()?.asByteArray() ?: ByteArray(0)
            AdvertisementData(
                transferSize = transferSize,
                totalSize = totalSize,
                totalParts = totalParts,
                hash = hash,
                randomHash = randomHash,
                originalHash = originalHash,
                hashmapSegment = hashmapSegment,
                flags = flags,
                segmentIndex = segmentIndex,
                totalSegments = totalSegments,
                requestId = requestId,
                isRequest = isRequest,
                isResponse = isResponse
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun buildHashmapSegment(mapHashes: List<ByteArray>, segment: Int, maxLen: Int): ByteArray {
        val start = segment * maxLen
        val end = min(start + maxLen, mapHashes.size)
        if (start >= end) return ByteArray(0)
        val bytes = ByteArray((end - start) * MAP_HASH_LEN)
        var offset = 0
        for (i in start until end) {
            val hash = mapHashes[i]
            System.arraycopy(hash, 0, bytes, offset, MAP_HASH_LEN)
            offset += MAP_HASH_LEN
        }
        return bytes
    }

    private fun applyHashmapSegment(resource: IncomingResource, segment: Int, segmentBytes: ByteArray) {
        val maxLen = resource.hashmapMaxLen
        val start = segment * maxLen
        val count = segmentBytes.size / MAP_HASH_LEN
        for (i in 0 until count) {
            val index = start + i
            if (index >= resource.hashmap.size) break
            val mapHash = segmentBytes.copyOfRange(i * MAP_HASH_LEN, i * MAP_HASH_LEN + MAP_HASH_LEN)
            resource.hashmap[index] = mapHash
        }
    }

    /** Requests the next batch, plus the next piece of the hashmap once the batch reaches the end of the known one. */
    private fun requestNextParts(resource: IncomingResource, send: (Int, Int, ByteArray) -> Unit) {
        resource.send = send
        if (resource.awaitingHashmap) return
        val end = min(resource.completeCount + resource.window, resource.totalParts)
        val missingHashes = ArrayList<ByteArray>()
        var index = resource.completeCount
        while (index < end) {
            val hash = resource.hashmap[index] ?: break
            if (resource.parts[index] == null) missingHashes.add(hash)
            index++
        }
        resource.requestedEnd = index
        resource.lastRequestedPart = (resource.completeCount until index).lastOrNull { resource.parts[it] == null } ?: -1

        val needsMoreHashmap = index < end
        val lastMapHash = if (needsMoreHashmap) {
            resource.hashmap.getOrNull(resource.hashmap.indexOfFirst { it == null } - 1)
        } else {
            null
        }
        resource.awaitingHashmap = needsMoreHashmap
        val requestPayload = buildRequestPayload(resource.hash, needsMoreHashmap, lastMapHash, missingHashes)
        send(RnsPacket.DATA, RnsPacket.RESOURCE_REQ, requestPayload)
    }

    private fun buildRequestPayload(
        hash: ByteArray,
        wantsMoreHashmap: Boolean,
        lastMapHash: ByteArray?,
        requestedHashes: List<ByteArray>
    ): ByteArray {
        val extra = if (wantsMoreHashmap && lastMapHash != null) MAP_HASH_LEN else 0
        val payload = ByteArray(1 + extra + HASH_LEN + requestedHashes.size * MAP_HASH_LEN)
        payload[0] = if (wantsMoreHashmap && lastMapHash != null) 0xFF.toByte() else 0x00
        var offset = 1
        if (wantsMoreHashmap && lastMapHash != null) {
            System.arraycopy(lastMapHash, 0, payload, offset, MAP_HASH_LEN)
            offset += MAP_HASH_LEN
        }
        System.arraycopy(hash, 0, payload, offset, HASH_LEN)
        offset += HASH_LEN
        requestedHashes.forEach { hashBytes ->
            System.arraycopy(hashBytes, 0, payload, offset, MAP_HASH_LEN)
            offset += MAP_HASH_LEN
        }
        return payload
    }

    private fun parseRequest(payload: ByteArray): RequestData? {
        if (payload.size < 1 + HASH_LEN) return null
        val wantsMoreHashmap = payload[0].toInt() and 0xFF == 0xFF
        var offset = 1
        val lastMapHash = if (wantsMoreHashmap) {
            if (payload.size < offset + MAP_HASH_LEN + HASH_LEN) return null
            val hash = payload.copyOfRange(offset, offset + MAP_HASH_LEN)
            offset += MAP_HASH_LEN
            hash
        } else {
            null
        }
        if (payload.size < offset + HASH_LEN) return null
        val hash = payload.copyOfRange(offset, offset + HASH_LEN)
        offset += HASH_LEN
        val remaining = payload.size - offset
        val hashes = ArrayList<ByteArray>()
        val count = remaining / MAP_HASH_LEN
        for (i in 0 until count) {
            val start = offset + i * MAP_HASH_LEN
            hashes.add(payload.copyOfRange(start, start + MAP_HASH_LEN))
        }
        return RequestData(
            hash = hash,
            wantsMoreHashmap = wantsMoreHashmap,
            lastMapHash = lastMapHash,
            requestedHashes = hashes
        )
    }

    private data class AssembledResource(val data: ByteArray, val proof: ByteArray)

    private fun assemble(resource: IncomingResource, link: RnsLink): AssembledResource? {
        val encryptedStream = concatenate(resource.parts)
        val decrypted = if (resource.encrypted) {
            link.decryptStream(encryptedStream) ?: return null
        } else {
            encryptedStream
        }
        if (decrypted.size <= RANDOM_HASH_SIZE) return null
        var data = decrypted.copyOfRange(RANDOM_HASH_SIZE, decrypted.size)
        if (resource.compressed) {
            data = decompressBzip2(data) ?: return null
        }
        val calculated = RnsHash.sha256(data + resource.randomHash)
        if (!calculated.contentEquals(resource.hash)) return null
        val proof = RnsHash.sha256(data + resource.hash)
        return AssembledResource(data, proof)
    }

    private fun concatenate(chunks: Array<ByteArray?>): ByteArray {
        val stream = ByteArrayOutputStream(chunks.sumOf { it?.size ?: 0 })
        chunks.forEach { if (it != null) stream.write(it, 0, it.size) }
        return stream.toByteArray()
    }

    private fun handleCompletedResource(
        resource: IncomingResource,
        data: ByteArray,
        link: RnsLink,
        sendProof: () -> Unit
    ) {
        val meta = ResourceMeta(
            requestId = resource.requestId,
            isRequest = resource.isRequest,
            isResponse = resource.isResponse,
            hasMetadata = resource.hasMetadata
        )
        if (resource.totalSegments <= 1 && !resource.split) {
            onResourceComplete(data, link, meta)
            return
        }

        val key = RnsHex.encode(resource.originalHash)
        val assembly = incomingSegments.getOrPut(key) {
            SegmentAssembly(
                originalHash = resource.originalHash,
                totalSegments = resource.totalSegments,
                totalSize = resource.totalSize,
                meta = meta
            )
        }
        assembly.lastActivityAt = System.currentTimeMillis()
        assembly.sendLastProof = sendProof
        assembly.proofRetries = 0
        val index = (resource.segmentIndex - 1).coerceIn(0, assembly.totalSegments - 1)
        if (assembly.segments[index] == null) {
            assembly.segments[index] = data
            assembly.receivedCount += 1
        }
        if (assembly.receivedCount >= assembly.totalSegments) {
            val combined = concatenate(assembly.segments)
            incomingSegments.remove(key)
            onResourceComplete(combined, link, assembly.meta)
        }
    }

    private fun decompressBzip2(data: ByteArray): ByteArray? {
        return try {
            BZip2CompressorInputStream(data.inputStream()).use { stream ->
                stream.readBytes()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun buildHmuPayload(hash: ByteArray, segment: Int, hashmapSegment: ByteArray): ByteArray {
        val packer = MessagePack.newDefaultBufferPacker()
        packer.packArrayHeader(2)
        packer.packInt(segment)
        packer.packBinaryHeader(hashmapSegment.size)
        packer.writePayload(hashmapSegment)
        packer.close()
        return hash + packer.toByteArray()
    }

    private fun advertiseSegmented(
        resourceData: ByteArray,
        link: RnsLink,
        requestId: ByteArray?,
        isResponse: Boolean,
        isRequest: Boolean,
        send: (Int, Int, ByteArray) -> Unit
    ): Boolean {
        val segments = splitSegments(resourceData)
        val first = createOutgoingResource(
            segmentData = segments.first(),
            link = link,
            segmentIndex = 1,
            totalSegments = segments.size,
            originalHash = null,
            totalSize = resourceData.size,
            requestId = requestId,
            isRequest = isRequest,
            isResponse = isResponse,
            send = send
        ) ?: return false
        outgoing[RnsHex.encode(first.hash)] = first
        if (segments.size > 1) {
            segmentQueues[RnsHex.encode(first.originalHash)] = SegmentQueue(
                originalHash = first.originalHash,
                segments = segments,
                totalSize = resourceData.size,
                requestId = requestId,
                isRequest = isRequest,
                isResponse = isResponse,
                nextIndex = 2
            )
        }
        val advPayload = buildAdvertisementPayload(first, link, segment = 0)
        send(RnsPacket.DATA, RnsPacket.RESOURCE_ADV, advPayload)
        return true
    }

    private fun splitSegments(data: ByteArray): List<ByteArray> {
        if (data.size <= MAX_EFFICIENT_SIZE) return listOf(data)
        val segments = ArrayList<ByteArray>()
        var offset = 0
        while (offset < data.size) {
            val end = min(offset + MAX_EFFICIENT_SIZE, data.size)
            segments.add(data.copyOfRange(offset, end))
            offset = end
        }
        return segments
    }

    private fun createOutgoingResource(
        segmentData: ByteArray,
        link: RnsLink,
        segmentIndex: Int,
        totalSegments: Int,
        originalHash: ByteArray?,
        totalSize: Int,
        requestId: ByteArray?,
        isRequest: Boolean,
        isResponse: Boolean,
        send: (Int, Int, ByteArray) -> Unit
    ): OutgoingResource? {
        val randomized = addRandomPrefix(segmentData)
        val encrypted = link.encryptStream(randomized.dataWithRandom) ?: return null
        val randomHash = randomized.hashRandom
        val transferSize = encrypted.size
        val resourceHash = RnsHash.sha256(segmentData + randomHash)
        val expectedProof = RnsHash.sha256(segmentData + resourceHash)
        val parts = splitParts(encrypted, link)
        val mapHashes = parts.map { part -> mapHash(randomHash, part) }
        val effectiveOriginal = originalHash ?: resourceHash
        return OutgoingResource(
            link = link,
            linkId = link.linkIdHex(),
            hash = resourceHash,
            randomHash = randomHash,
            originalHash = effectiveOriginal,
            segmentIndex = segmentIndex,
            totalSegments = totalSegments,
            split = totalSegments > 1,
            hasMetadata = false,
            requestId = requestId,
            isRequest = isRequest,
            isResponse = isResponse,
            dataPlain = segmentData,
            encryptedData = encrypted,
            expectedProof = expectedProof,
            mapHashes = mapHashes,
            parts = parts,
            transferSize = transferSize,
            totalSize = totalSize,
            send = send
        )
    }
}

private fun RnsLink.linkIdHex(): String = RnsHex.encode(linkId)
