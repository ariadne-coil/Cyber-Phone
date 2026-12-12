package org.fossify.mesh.rns

/**
 * Recognizes copies of a packet. To get through on difficult networks, every packet is sent to several addresses and
 * over several interfaces, so a phone receives most of them more than once, its own ones included.
 */
internal class RecentPackets(private val limit: Int = 8192, private val keepForMs: Long = 5_000L) {
    private val seenAt = LinkedHashMap<Long, Long>()

    /** Returns false when the same packet has been added before. */
    @Synchronized
    fun add(raw: ByteArray, now: Long = System.currentTimeMillis()): Boolean {
        val oldest = seenAt.entries.iterator()
        while (oldest.hasNext()) {
            val age = now - oldest.next().value
            if (seenAt.size < limit && age <= keepForMs) break
            oldest.remove()
        }
        return seenAt.putIfAbsent(fingerprint(raw), now) == null
    }

    @Synchronized
    fun clear() = seenAt.clear()

    /** FNV-1a with 64 bits. Leaves out the second byte, the hop count, because it changes on the way. */
    private fun fingerprint(raw: ByteArray): Long {
        var hash = -0x340d631b7bdddcdbL
        for (i in raw.indices) {
            if (i == 1) continue
            hash = (hash xor (raw[i].toLong() and 0xFF)) * 0x100000001b3L
        }
        return hash
    }
}
