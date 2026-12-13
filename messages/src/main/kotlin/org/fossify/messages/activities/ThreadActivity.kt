package org.fossify.messages.activities

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlarmManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
import android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.drawable.LayerDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Build
import android.os.SystemClock
import android.provider.ContactsContract
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.Telephony
import android.provider.Telephony.Sms.MESSAGE_TYPE_QUEUED
import android.provider.Telephony.Sms.STATUS_NONE
import android.telephony.SmsManager
import android.telephony.SmsMessage
import android.telephony.SubscriptionInfo
import android.telephony.TelephonyManager
import android.text.TextUtils
import android.text.format.DateUtils
import android.text.format.DateUtils.FORMAT_NO_YEAR
import android.text.format.DateUtils.FORMAT_SHOW_DATE
import android.text.format.DateUtils.FORMAT_SHOW_TIME
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MenuItem
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import androidx.emoji2.emojipicker.EmojiPickerView
import android.widget.PopupWindow
import android.widget.TextView
import androidx.core.view.doOnLayout
import androidx.core.view.setPadding
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.view.inputmethod.EditorInfo
import android.widget.RelativeLayout
import android.widget.ScrollView
import android.widget.Toast
import android.webkit.MimeTypeMap
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.appcompat.content.res.AppCompatResources
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.documentfile.provider.DocumentFile
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import org.fossify.commons.dialogs.ConfirmationDialog
import org.fossify.commons.dialogs.PermissionRequiredDialog
import org.fossify.commons.dialogs.RadioGroupDialog
import org.fossify.commons.extensions.addBlockedNumber
import org.fossify.commons.extensions.applyColorFilter
import org.fossify.commons.extensions.beGone
import org.fossify.commons.extensions.beVisible
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.copyToClipboard
import org.fossify.commons.extensions.darkenColor
import org.fossify.commons.extensions.formatDate
import org.fossify.commons.extensions.getBottomNavigationBackgroundColor
import org.fossify.commons.extensions.getContrastColor
import org.fossify.commons.extensions.getFilenameFromPath
import org.fossify.commons.extensions.getFilenameFromUri
import org.fossify.commons.extensions.getMyContactsCursor
import org.fossify.commons.extensions.getMyFileUri
import org.fossify.commons.extensions.getProperBackgroundColor
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.extensions.getTextSize
import org.fossify.commons.extensions.hideKeyboard
import org.fossify.commons.extensions.insetsController
import org.fossify.commons.extensions.isDynamicTheme
import org.fossify.commons.extensions.isVisible
import org.fossify.commons.extensions.launchActivityIntent
import org.fossify.commons.extensions.maybeShowNumberPickerDialog
import org.fossify.commons.extensions.normalizeString
import org.fossify.commons.extensions.notificationManager
import org.fossify.commons.extensions.onTextChangeListener
import org.fossify.commons.extensions.openRequestExactAlarmSettings
import org.fossify.commons.extensions.realScreenSize
import org.fossify.commons.extensions.showErrorToast
import org.fossify.commons.extensions.showKeyboard
import org.fossify.commons.extensions.toast
import org.fossify.commons.extensions.updateTextColors
import org.fossify.commons.extensions.value
import org.fossify.commons.extensions.viewBinding
import org.fossify.commons.helpers.ContactsHelper
import org.fossify.commons.helpers.ExportResult
import org.fossify.commons.helpers.KEY_PHONE
import org.fossify.commons.helpers.MyContactsContentProvider
import org.fossify.commons.helpers.NavigationIcon
import org.fossify.commons.helpers.PERMISSION_READ_PHONE_STATE
import org.fossify.commons.helpers.SimpleContactsHelper
import org.fossify.commons.helpers.VcfExporter
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.commons.helpers.isSPlus
import org.fossify.commons.models.PhoneNumber
import org.fossify.commons.models.RadioItem
import org.fossify.commons.models.SimpleContact
import org.fossify.mesh.MeshContactHelper
import org.fossify.messages.R
import org.fossify.messages.adapters.AttachmentsAdapter
import org.fossify.messages.adapters.AutoCompleteTextViewAdapter
import org.fossify.messages.adapters.ThreadAdapter
import org.fossify.messages.databinding.ActivityThreadBinding
import org.fossify.messages.databinding.ItemSelectedContactBinding
import org.fossify.messages.dialogs.EditContactKeyDialog
import org.fossify.messages.dialogs.GroupMessageSendDialog
import org.fossify.messages.dialogs.InvalidNumberDialog
import org.fossify.messages.dialogs.RenameConversationDialog
import org.fossify.messages.dialogs.ScheduleMessageDialog
import org.fossify.messages.extensions.clearExpiredScheduledMessages
import org.fossify.messages.extensions.config
import org.fossify.messages.extensions.conversationsDB
import org.fossify.messages.extensions.copyToUri
import org.fossify.messages.extensions.createTemporaryThread
import org.fossify.messages.extensions.deleteConversation
import org.fossify.messages.extensions.deleteMessage
import org.fossify.messages.extensions.deleteScheduledMessage
import org.fossify.messages.extensions.deleteSmsDraft
import org.fossify.messages.extensions.dialNumber
import org.fossify.messages.extensions.emptyMessagesRecycleBinForConversation
import org.fossify.messages.extensions.filterNotInByKey
import org.fossify.messages.extensions.getAddresses
import org.fossify.messages.extensions.getDefaultKeyboardHeight
import org.fossify.messages.extensions.getFileSizeFromUri
import org.fossify.messages.extensions.getMessages
import org.fossify.messages.extensions.getSmsDraft
import org.fossify.messages.extensions.getThreadId
import org.fossify.messages.extensions.getThreadParticipants
import org.fossify.messages.extensions.getThreadTitle
import org.fossify.messages.extensions.getExtensionFromMimeType
import org.fossify.messages.extensions.indexOfFirstOrNull
import org.fossify.messages.extensions.isGifMimeType
import org.fossify.messages.extensions.isImageMimeType
import org.fossify.messages.extensions.launchConversationDetails
import org.fossify.messages.extensions.markMessageRead
import org.fossify.messages.extensions.markThreadMessagesRead
import org.fossify.messages.extensions.markThreadMessagesUnread
import org.fossify.messages.extensions.messageCategoryCacheDB
import org.fossify.messages.extensions.messageReactionsDB
import org.fossify.messages.extensions.messagesDB
import org.fossify.messages.extensions.moveMessageToRecycleBin
import org.fossify.messages.extensions.onScroll
import org.fossify.messages.extensions.removeDiacriticsIfNeeded
import org.fossify.messages.extensions.removeBlockedNumberCompat
import org.fossify.messages.extensions.renameConversation
import org.fossify.messages.extensions.restoreAllMessagesFromRecycleBinForConversation
import org.fossify.messages.extensions.restoreMessageFromRecycleBin
import org.fossify.messages.extensions.saveSmsDraft
import org.fossify.messages.extensions.shouldUnarchive
import org.fossify.commons.extensions.normalizePhoneNumber
import org.fossify.messages.extensions.showWithAnimation
import org.fossify.messages.extensions.subscriptionManagerCompat
import org.fossify.messages.extensions.toArrayList
import org.fossify.messages.extensions.toSortedMessages
import org.fossify.messages.extensions.updateConversationArchivedStatus
import org.fossify.messages.extensions.updateLastConversationMessage
import org.fossify.messages.extensions.updateScheduledMessagesThreadId
import org.fossify.messages.helpers.AudioPlayerManager
import org.fossify.messages.helpers.CAPTURE_AUDIO_INTENT
import org.fossify.messages.helpers.CAPTURE_PHOTO_INTENT
import org.fossify.messages.helpers.CAPTURE_VIDEO_INTENT
import org.fossify.messages.helpers.CyberIdentityQr
import org.fossify.messages.helpers.E2eManager
import org.fossify.messages.helpers.FILE_SIZE_NONE
import org.fossify.messages.helpers.IS_LAUNCHED_FROM_SHORTCUT
import org.fossify.messages.helpers.IS_RECYCLE_BIN
import org.fossify.messages.helpers.MESSAGES_LIMIT
import org.fossify.messages.helpers.MeshDiscoveryManager
import org.fossify.messages.helpers.PICK_CONTACT_INTENT
import org.fossify.messages.helpers.PICK_DOCUMENT_INTENT
import org.fossify.messages.helpers.PICK_PHOTO_INTENT
import org.fossify.messages.helpers.PICK_SAVE_DIR_INTENT
import org.fossify.messages.helpers.PICK_SAVE_FILE_INTENT
import org.fossify.messages.helpers.PICK_VIDEO_INTENT
import org.fossify.messages.helpers.WALLET_RESPOND_REQUEST_INTENT
import org.fossify.messages.helpers.WALLET_SEND_TOKEN_INTENT
import org.fossify.messages.helpers.SEARCHED_MESSAGE_ID
import org.fossify.messages.helpers.THREAD_ATTACHMENT_URI
import org.fossify.messages.helpers.THREAD_ATTACHMENT_URIS
import org.fossify.messages.helpers.THREAD_AUTO_SEND
import org.fossify.messages.helpers.THREAD_ID
import org.fossify.messages.helpers.THREAD_NUMBER
import org.fossify.messages.helpers.THREAD_TEXT
import org.fossify.messages.helpers.THREAD_TITLE
import org.fossify.messages.helpers.EXTRA_WALLET_PAYMENT_REQUEST_TEXT
import org.fossify.messages.helpers.EXTRA_WALLET_REQUEST_ACTION
import org.fossify.messages.helpers.EXTRA_WALLET_SECURE_CHANNEL
import org.fossify.messages.helpers.EXTRA_WALLET_TOKEN_TEXT
import org.fossify.messages.helpers.AttachmentKind
import android.view.ViewGroup
import org.fossify.commons.extensions.getAlertDialogBuilder
import org.fossify.commons.extensions.setupDialogStuff
import org.fossify.messages.helpers.ReactionHelper
import org.fossify.messages.helpers.ReactionType
import org.fossify.messages.helpers.generateRandomId
import org.fossify.messages.helpers.refreshConversations
import org.fossify.messages.helpers.refreshMessages
import org.fossify.commons.views.MyTextView
import org.fossify.messages.messaging.cancelScheduleSendPendingIntent
import org.fossify.messages.messaging.isLongMmsMessage
import org.fossify.messages.messaging.isShortCodeWithLetters
import org.fossify.messages.messaging.scheduleMessage
import org.fossify.messages.messaging.sendMessageCompat
import org.fossify.messages.models.Attachment
import org.fossify.messages.models.AttachmentSelection
import org.fossify.messages.models.Conversation
import org.fossify.messages.models.Events
import org.fossify.messages.models.Message
import org.fossify.messages.models.MessageAttachment
import org.fossify.messages.models.MessageCategoryCache
import org.fossify.messages.models.MessageReaction
import org.fossify.messages.models.SIMCard
import org.fossify.messages.models.ThreadItem
import org.fossify.messages.models.ThreadItem.ThreadDateTime
import org.fossify.messages.models.ThreadItem.ThreadError
import org.fossify.messages.models.ThreadItem.ThreadSending
import org.fossify.messages.models.ThreadItem.ThreadSent
import org.fossify.mesh.MeshConfig
import org.fossify.mesh.MeshMode
import org.fossify.mesh.lxmf.LxmfAddress
import org.fossify.mesh.lxmf.LxmfAttachmentPayload
import org.fossify.mesh.lxmf.LxmfAttachments
import org.fossify.mesh.lxmf.LxmfRouter
import org.fossify.messages.views.RichContentEditText
import org.fossify.mesh.lxmf.LxmfStore
import org.fossify.mesh.rns.RnsNode
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode
import org.joda.time.DateTime
import java.io.File
import java.util.concurrent.ConcurrentHashMap

class ThreadActivity : SimpleActivity() {
    private var threadId = 0L
    private var currentSIMCardIndex = 0
    private var isActivityVisible = false
    private var refreshedSinceSent = false
    private var threadItems: List<ThreadItem> = emptyList()
    private var bus: EventBus? = null
    private var conversation: Conversation? = null
    private var participants = ArrayList<SimpleContact>()
    private var privateContacts = ArrayList<SimpleContact>()
    private var messages: List<Message> = emptyList()
    private val availableSIMCards = ArrayList<SIMCard>()
    private var pendingAttachmentsToSave: List<Attachment>? = null
    private var capturedImageUri: Uri? = null
    private var loadingOlderMessages = false
    private var allMessagesFetched = false
    private var isJumpingToMessage = false
    private var isRecycleBin = false
    private var isLaunchedFromShortcut = false
    private var hasDeferredThreadRefresh = false
    private var hasIntentAutoSendTriggered = false
    private var isSpamThread = false
    private var reactionPopup: PopupWindow? = null
    private var myReactionsByMessageId: Map<Long, String> = emptyMap()
    private var suppressReactionDismissForClick = false

    private var isScheduledMessage: Boolean = false
    private var isGroupMessageConfirmationVisible = false
    private var messageToResend: ThreadError? = null
    private var scheduledMessage: Message? = null
    private lateinit var scheduledDateTime: DateTime

    private var isAttachmentPickerVisible = false
    private var changedIdentityDialog: AlertDialog? = null
    private val shownChangedIdentities = HashSet<String>()

    /** A key in the contact that is not the one the conversation uses. */
    @Volatile
    private var differentContactKey: String? = null

    private val binding by viewBinding(ActivityThreadBinding::inflate)
    private var pendingActivityResultCode: Int? = null
    private val activityResultLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val requestCode = pendingActivityResultCode ?: return@registerForActivityResult
            pendingActivityResultCode = null
            handleActivityResult(requestCode, result.resultCode, result.data)
        }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        finish()
        startActivity(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        E2eManager.ensureKeyPair(this)
        setupOptionsMenu()
        refreshMenuItems()
        setupEdgeToEdge(
            padBottomImeAndSystem = listOf(
                binding.messageHolder.root,
                binding.shortCodeHolder.root
            )
        )
        setupMessagingEdgeToEdge()
        setupMaterialScrollListener(null, binding.threadAppbar)

        val extras = intent.extras
        if (extras == null) {
            toast(org.fossify.commons.R.string.unknown_error_occurred)
            finish()
            return
        }

        threadId = intent.getLongExtra(THREAD_ID, 0L)
        intent.getStringExtra(THREAD_TITLE)?.let {
            binding.threadToolbar.title = it
        }
        isRecycleBin = intent.getBooleanExtra(IS_RECYCLE_BIN, false)
        isLaunchedFromShortcut = intent.getBooleanExtra(IS_LAUNCHED_FROM_SHORTCUT, false)

        bus = EventBus.getDefault()
        bus!!.register(this)

        loadConversation()
        setupAttachmentPickerView()
        hideAttachmentPicker()
        maybeSetupRecycleBinView()
    }

    override fun onResume() {
        super.onResume()
        setupTopAppBar(
            topAppBar = binding.threadAppbar,
            navigationIcon = NavigationIcon.Arrow,
            topBarColor = getProperBackgroundColor()
        )

        isActivityVisible = true

        notificationManager.cancel(threadId.hashCode())

        ensureBackgroundThread {
            val newConv = conversationsDB.getConversationWithThreadId(threadId)
            if (newConv != null) {
                conversation = newConv
                runOnUiThread {
                    setupThreadTitle()
                }
            }

            if (!intent.getBooleanExtra(THREAD_AUTO_SEND, false)) {
                val smsDraft = getSmsDraft(threadId)
                if (smsDraft.isNotEmpty()) {
                    runOnUiThread {
                        binding.messageHolder.threadTypeMessage.setText(smsDraft)
                        binding.messageHolder.threadTypeMessage.setSelection(smsDraft.length)
                    }
                }
            }

            markThreadMessagesRead(threadId)
        }

        val bottomBarColor = getBottomBarColor()
        binding.messageHolder.root.setBackgroundColor(bottomBarColor)
        binding.shortCodeHolder.root.setBackgroundColor(bottomBarColor)
    }

    override fun onPause() {
        super.onPause()
        saveDraftMessage()
        bus?.post(Events.RefreshConversations())
        isActivityVisible = false
    }

    override fun onStop() {
        super.onStop()
        AudioPlayerManager.release()
        saveDraftMessage()
    }

    override fun onBackPressedCompat(): Boolean {
        isAttachmentPickerVisible = false
        return if (binding.messageHolder.attachmentPickerHolder.isVisible()) {
            hideAttachmentPicker()
            true
        } else {
            false
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        bus?.unregister(this)
    }

    private fun saveDraftMessage() {
        val draftMessage = binding.messageHolder.threadTypeMessage.value
        ensureBackgroundThread {
            if (draftMessage.isNotEmpty() && getAttachmentSelections().isEmpty()) {
                saveSmsDraft(draftMessage, threadId)
            } else {
                deleteSmsDraft(threadId)
            }
        }
    }

    private fun refreshMenuItems() {
        val firstPhoneNumber = participants.firstOrNull()?.phoneNumbers?.firstOrNull()?.value
        val archiveAvailable = config.isArchiveAvailable
        val canUseE2e = participants.size == 1 && !isSpecialNumber() && !isRecycleBin && !isMeshThread()
        val meshMode = MeshConfig.newInstance(this).getMeshMode()
        val canUseMeshDiscovery = participants.size == 1 && !isSpecialNumber() && !isRecycleBin && !isMeshThread() &&
            meshMode != MeshMode.STANDARD_ONLY
        val meshAddress = participants.firstOrNull()?.let { MeshDiscoveryManager.getMeshAddressForContact(this, it) }
        val canEditContactKey = canUseE2e && participants.firstOrNull()?.let {
            it.rawId > 0 || it.contactId > 0
        } == true
        val hasSharedSecret = E2eManager.hasSharedSecret(this, threadId)
        val isThreadEncrypted = E2eManager.isThreadEncrypted(this, threadId)
        binding.threadToolbar.menu.apply {
            findItem(R.id.delete).isVisible = threadItems.isNotEmpty()
            findItem(R.id.restore).isVisible = threadItems.isNotEmpty() && isRecycleBin
            findItem(R.id.archive).isVisible =
                threadItems.isNotEmpty() && conversation?.isArchived == false && !isRecycleBin && archiveAvailable
            findItem(R.id.unarchive).isVisible =
                threadItems.isNotEmpty() && conversation?.isArchived == true && !isRecycleBin && archiveAvailable
            findItem(R.id.rename_conversation).isVisible =
                participants.size > 1 && conversation != null && !isRecycleBin
            findItem(R.id.conversation_details).isVisible = conversation != null && !isRecycleBin
            findItem(R.id.block_number).title =
                getString(R.string.mark_as_spam_block)
            findItem(R.id.block_number).isVisible = !isRecycleBin && !isSpamThread
            findItem(R.id.mark_as_not_spam).isVisible = !isRecycleBin && isSpamThread
            findItem(R.id.dial_number).isVisible =
                participants.size == 1 && !isSpecialNumber() && !isRecycleBin
            findItem(R.id.manage_people).isVisible = !isSpecialNumber() && !isRecycleBin
            findItem(R.id.mark_as_unread).isVisible = threadItems.isNotEmpty() && !isRecycleBin

            // allow saving number in cases when we don't have it stored yet
            findItem(R.id.add_number_to_contact).isVisible =
                participants.size == 1 && participants.first().name == firstPhoneNumber && !isRecycleBin
            findItem(R.id.copy_number).isVisible =
                participants.size == 1 && !firstPhoneNumber.isNullOrEmpty() && !isRecycleBin

            findItem(R.id.exchange_keys).isVisible = canUseE2e
            findItem(R.id.encrypt_messages).isVisible = canUseE2e
            // Without a key nothing is sent in an encrypted conversation, so turning encryption off has to stay possible.
            findItem(R.id.encrypt_messages).isEnabled = hasSharedSecret || isThreadEncrypted
            findItem(R.id.encrypt_messages).isChecked = isThreadEncrypted
            findItem(R.id.edit_contact_key).isVisible = canEditContactKey
            findItem(R.id.exchange_mesh_address).isVisible = canUseMeshDiscovery
            findItem(R.id.start_mesh_chat).isVisible = canUseMeshDiscovery && !meshAddress.isNullOrBlank()
            findItem(R.id.share_identity_vcard).isVisible = participants.isNotEmpty() && !isSpecialNumber() && !isRecycleBin
        }
        updateSpamThreadStatus()
    }

    private fun updateSpamThreadStatus() {
        if (threadId <= 0L) {
            return
        }
        val menu = binding.threadToolbar.menu
        ensureBackgroundThread {
            val cached = messageCategoryCacheDB.getByThreadIds(listOf(threadId)).firstOrNull()
            val isSpam = cached?.category == 2 && cached.isBlocked == 1
            runOnUiThread {
                isSpamThread = isSpam
                menu.findItem(R.id.block_number)?.isVisible = !isRecycleBin && !isSpamThread
                menu.findItem(R.id.mark_as_not_spam)?.isVisible = !isRecycleBin && isSpamThread
            }
        }
    }

    private fun setupOptionsMenu() {
        binding.threadToolbar.setOnMenuItemClickListener { menuItem ->
            if (participants.isEmpty()) return@setOnMenuItemClickListener true
            return@setOnMenuItemClickListener handleMenuItemAction(menuItem)
        }
    }

    fun showReactionPicker(message: Message, anchor: View) {
        if (isRecycleBin || reactionTarget(message) == null) {
            return
        }
        dismissReactionPicker()
        suppressReactionDismissForClick = true

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundResource(R.drawable.reaction_picker_background)
            setPadding(resources.getDimensionPixelSize(R.dimen.tiny_margin))
        }

        val myReaction = myReactionsByMessageId[message.id]?.let { ReactionHelper.normalizeEmoji(it) }
        fun addPickerItem(label: String, isSelected: Boolean, description: String?, onClick: () -> Unit) {
            val itemView = TextView(this).apply {
                text = label
                textSize = 18f
                contentDescription = description
                setPadding(resources.getDimensionPixelSize(R.dimen.tiny_margin))
                if (isSelected) {
                    setBackgroundResource(R.drawable.item_reaction_background)
                }
                setOnClickListener {
                    dismissReactionPicker()
                    onClick()
                }
            }
            container.addView(itemView)
        }

        // Same tapbacks and order as iMessage, then "+" for any other emoji (iOS 18+).
        ReactionType.TAPBACKS.forEach { type ->
            addPickerItem(type.emoji, myReaction == ReactionHelper.normalizeEmoji(type.emoji), null) {
                sendReaction(message, type, type.emoji)
            }
        }
        val customReaction = myReaction?.takeIf { ReactionType.fromEmoji(it) == null }
        addPickerItem(
            label = customReaction?.let { myReactionsByMessageId[message.id] } ?: "➕",
            isSelected = customReaction != null,
            description = getString(R.string.add_reaction)
        ) {
            showEmojiReactionPicker(message)
        }

        val popup = PopupWindow(
            container,
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
            true
        ).apply {
            isOutsideTouchable = true
            setOnDismissListener {
                reactionPopup = null
                suppressReactionDismissForClick = false
            }
        }
        reactionPopup = popup
        popup.showAsDropDown(anchor, 0, -anchor.height)
    }

    fun dismissReactionPicker() {
        reactionPopup?.dismiss()
        reactionPopup = null
        suppressReactionDismissForClick = false
    }

    private fun showEmojiReactionPicker(message: Message) {
        var dialog: AlertDialog? = null
        val picker = EmojiPickerView(this).apply {
            setOnEmojiPickedListener { item ->
                dialog?.dismiss()
                val type = ReactionType.fromEmoji(item.emoji) ?: ReactionType.CUSTOM
                val emoji = if (type == ReactionType.CUSTOM) item.emoji else type.emoji
                sendReaction(message, type, emoji)
            }
        }
        // EmojiPickerView sizes its emoji cells once, from the width its grid has when the first
        // cell is created. Inside a dialog that can happen before the grid is measured (width 0),
        // which yields a cell size of -1, i.e. MATCH_PARENT: every cell fills the grid, nothing
        // is visible, and drawing a cell's ripple runs out of memory. AlertDialog also replaces a
        // custom view's layout params, so the size can't be set on the picker directly. Add the
        // picker to a wrapper only once the wrapper is laid out, with its exact size.
        val pickerHeight = resources.getDimensionPixelSize(R.dimen.emoji_reaction_picker_height)
        val pickerContainer = FrameLayout(this).apply {
            minimumHeight = pickerHeight
            doOnLayout { container ->
                (container as ViewGroup).addView(
                    picker,
                    FrameLayout.LayoutParams(container.width, pickerHeight)
                )
            }
        }
        getAlertDialogBuilder()
            .setNegativeButton(org.fossify.commons.R.string.cancel, null)
            .apply {
                setupDialogStuff(pickerContainer, this, R.string.add_reaction) { alertDialog ->
                    dialog = alertDialog
                }
            }
    }

    /** Quoted text of the message, or the kind of its first attachment when it has no text. */
    private fun reactionTarget(message: Message): Pair<String?, AttachmentKind?>? {
        val text = message.body.trim()
        if (text.isNotEmpty()) {
            return text to null
        }
        val attachment = message.attachment?.attachments?.firstOrNull() ?: return null
        return null to AttachmentKind.fromMimetype(attachment.mimetype)
    }

    /** Sends [emoji] as a reaction, or removes it if it's already my reaction (like iMessage). */
    private fun sendReaction(message: Message, reactionType: ReactionType, emoji: String) {
        val (targetText, targetAttachment) = reactionTarget(message) ?: return
        val current = myReactionsByMessageId[message.id]
        val isRemoval = current != null &&
            ReactionHelper.normalizeEmoji(current) == ReactionHelper.normalizeEmoji(emoji)
        val addresses = participants.getAddresses()
        val subscriptionId = availableSIMCards.getOrNull(currentSIMCardIndex)?.subscriptionId
            ?: SmsManager.getDefaultSmsSubscriptionId()
        val reactionMessage = ReactionHelper.buildTapback(
            type = reactionType,
            emoji = emoji,
            targetText = targetText,
            targetAttachment = targetAttachment,
            isRemoval = isRemoval
        )
        try {
            sendMessageCompat(reactionMessage, addresses, subscriptionId, emptyList())
        } catch (e: IllegalStateException) {
            showErrorToast(e)
            return
        }
        ensureBackgroundThread {
            ReactionHelper.applyTapback(
                context = this,
                targetMessageId = message.id,
                threadId = message.threadId,
                sender = ReactionHelper.SENDER_ME,
                isMine = true,
                emoji = emoji,
                isRemoval = isRemoval
            )
            runOnUiThread {
                updateReactionMap(getOrCreateThreadAdapter())
            }
        }
    }

    private fun handleMenuItemAction(menuItem: MenuItem): Boolean {
        when (menuItem.itemId) {
            R.id.block_number -> tryBlocking()
            R.id.delete -> askConfirmDelete()
            R.id.restore -> askConfirmRestoreAll()
            R.id.archive -> archiveConversation()
            R.id.unarchive -> unarchiveConversation()
            R.id.rename_conversation -> renameConversation()
            R.id.conversation_details -> launchConversationDetails(threadId)
            R.id.exchange_keys -> sendKeyExchange()
            R.id.exchange_mesh_address -> sendMeshAddressExchange()
            R.id.start_mesh_chat -> startMeshChat()
            R.id.share_identity_vcard -> shareIdentityVCardInline()
            R.id.encrypt_messages -> toggleEncryption(menuItem)
            R.id.edit_contact_key -> editContactKey()
            R.id.mark_as_not_spam -> markAsNotSpam()
            R.id.add_number_to_contact -> addNumberToContact()
            R.id.copy_number -> copyNumberToClipboard()
            R.id.dial_number -> dialNumber()
            R.id.manage_people -> managePeople()
            R.id.mark_as_unread -> markAsUnread()
            else -> return false
        }

        return true
    }

    private fun sendKeyExchange() {
        if (participants.size != 1 || isSpecialNumber() || isRecycleBin || isMeshThread()) {
            return
        }
        val address = participants.getAddresses().firstOrNull()
        if (address.isNullOrBlank()) {
            showErrorToast(getString(org.fossify.commons.R.string.unknown_error_occurred))
            return
        }

        val subscriptionId = availableSIMCards.getOrNull(currentSIMCardIndex)?.subscriptionId
            ?: SmsManager.getDefaultSmsSubscriptionId()
        val message = E2eManager.buildKeyExchangeMessage(this)
        E2eManager.markKeySent(this, threadId)
        sendMessageCompat(message, listOf(address), subscriptionId, emptyList())
        toast(R.string.e2e_key_exchange_sent)
    }

    private fun sendMeshAddressExchange() {
        if (participants.size != 1 || isSpecialNumber() || isRecycleBin || isMeshThread()) {
            return
        }
        val address = participants.getAddresses().firstOrNull()
        if (address.isNullOrBlank()) {
            showErrorToast(getString(org.fossify.commons.R.string.unknown_error_occurred))
            return
        }
        val message = MeshDiscoveryManager.buildMeshAddressMessage(this) ?: run {
            showErrorToast(getString(org.fossify.commons.R.string.unknown_error_occurred))
            return
        }
        val subscriptionId = availableSIMCards.getOrNull(currentSIMCardIndex)?.subscriptionId
            ?: SmsManager.getDefaultSmsSubscriptionId()
        sendMessageCompat(message, listOf(address), subscriptionId, emptyList())
        toast(R.string.mesh_address_exchange_sent)
    }

    private fun startMeshChat() {
        val contact = participants.firstOrNull() ?: return
        val meshAddress = MeshDiscoveryManager.getMeshAddressForContact(this, contact) ?: return
        val newThreadId = getThreadId(setOf(meshAddress))
        Intent(this, ThreadActivity::class.java).apply {
            putExtra(THREAD_ID, newThreadId)
            putExtra(THREAD_TITLE, contact.name)
            putExtra(THREAD_NUMBER, meshAddress)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            startActivity(this)
        }
    }

    private fun shareIdentityVCardInline() {
        if (isRecycleBin || isSpecialNumber()) {
            return
        }

        ensureBackgroundThread {
            val meshUri = MeshDiscoveryManager.getLocalMeshAddress(this)
            if (meshUri.isNullOrBlank()) {
                runOnUiThread {
                    showErrorToast(getString(org.fossify.commons.R.string.unknown_error_occurred))
                }
                return@ensureBackgroundThread
            }

            val payload = CyberIdentityQr.buildVCard(
                displayName = getProfileDisplayNameForIdentity(),
                phoneNumber = getProfilePhoneNumberForIdentity(),
                meshUri = meshUri,
                e2ePublicKeyBase64 = E2eManager.getPublicKeyBase64(this),
                walletOnchainAddress = getLocalWalletOnchainAddress(),
                walletLightningDestination = getLocalWalletLightningAddress(),
            )

            runCatching {
                val outputFile = File.createTempFile("cyber_identity_", ".vcf", getAttachmentsDir())
                outputFile.writeText(payload, Charsets.UTF_8)
                getMyFileUri(outputFile)
            }.onSuccess { uri ->
                runOnUiThread {
                    addAttachment(uri)
                    toast(R.string.identity_vcard_attached)
                }
            }.onFailure { error ->
                runOnUiThread {
                    val exception = error as? Exception ?: Exception(error)
                    showErrorToast(exception)
                }
            }
        }
    }

    private fun getLocalWalletOnchainAddress(): String? {
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        val selectedId = prefs.getString(WALLET_SELECTED_FEDERATION_ID, "")?.trim().orEmpty()
        val scoped = if (selectedId.isNotBlank()) {
            prefs.getString("${WALLET_LAST_ONCHAIN_ADDRESS}_$selectedId", "")?.trim().orEmpty()
        } else {
            ""
        }
        if (scoped.isNotBlank()) return scoped
        return prefs.getString(WALLET_LAST_ONCHAIN_ADDRESS, "")?.trim()?.takeIf { it.isNotBlank() }
    }

    private fun getLocalWalletLightningAddress(): String? {
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        val selectedId = prefs.getString(WALLET_SELECTED_FEDERATION_ID, "")?.trim().orEmpty()
        val scoped = if (selectedId.isNotBlank()) {
            prefs.getString("${WALLET_LAST_LIGHTNING_ADDRESS}_$selectedId", "")?.trim().orEmpty()
        } else {
            ""
        }
        if (scoped.isNotBlank()) return scoped
        return prefs.getString(WALLET_LAST_LIGHTNING_ADDRESS, "")?.trim()?.takeIf { it.isNotBlank() }
    }

    private fun getProfileDisplayNameForIdentity(): String? {
        if (!hasAndroidPermission(Manifest.permission.READ_CONTACTS)) return null
        return contentResolver.query(
            ContactsContract.Profile.CONTENT_URI,
            arrayOf(ContactsContract.Profile.DISPLAY_NAME_PRIMARY),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }?.trim()?.takeIf { it.isNotBlank() }
    }

    private fun getProfilePhoneNumberForIdentity(): String? {
        val profilePhone = getProfilePhoneNumberFromContact()
        if (!profilePhone.isNullOrBlank()) {
            return profilePhone
        }
        return getProfilePhoneNumberFromSubscriptions()
    }

    private fun getProfilePhoneNumberFromContact(): String? {
        if (!hasAndroidPermission(Manifest.permission.READ_CONTACTS)) return null
        val profileId = contentResolver.query(
            ContactsContract.Profile.CONTENT_URI,
            arrayOf(ContactsContract.Profile._ID),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getLong(0) else null
        } ?: return null

        return contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
            "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID}=?",
            arrayOf(profileId.toString()),
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }?.trim()?.takeIf { it.isNotBlank() }
    }

    @SuppressLint("MissingPermission")
    private fun getProfilePhoneNumberFromSubscriptions(): String? {
        val canReadLineNumber =
            hasAndroidPermission(Manifest.permission.READ_PHONE_STATE) ||
                hasAndroidPermission(Manifest.permission.READ_PHONE_NUMBERS) ||
                hasAndroidPermission(Manifest.permission.READ_SMS)
        if (!canReadLineNumber) return null

        val subscriptionManager = subscriptionManagerCompat()
        val subs = runCatching { subscriptionManager.activeSubscriptionInfoList }.getOrNull().orEmpty()
        for (sub in subs) {
            val number = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    subscriptionManager.getPhoneNumber(sub.subscriptionId)
                } else {
                    @Suppress("DEPRECATION")
                    sub.number
                }
            }.getOrNull()?.trim().orEmpty()
            if (number.isNotBlank()) {
                return number
            }
        }

        val telephonyManager = getSystemService(TelephonyManager::class.java)
        val line1 = runCatching {
            @Suppress("DEPRECATION")
            telephonyManager?.line1Number
        }.getOrNull()?.trim().orEmpty()
        return line1.takeIf { it.isNotBlank() }
    }

    private fun hasAndroidPermission(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
    }

    private fun toggleEncryption(menuItem: MenuItem) {
        val enable = !menuItem.isChecked
        if (enable && !E2eManager.hasSharedSecret(this, threadId)) {
            toast(R.string.e2e_no_shared_key)
            return
        }
        E2eManager.setThreadEncrypted(this, threadId, enable)
        menuItem.isChecked = enable
        toast(if (enable) R.string.e2e_encryption_enabled else R.string.e2e_encryption_disabled)
    }

    private fun editContactKey() {
        val contact = participants.firstOrNull() ?: return
        if (contact.rawId <= 0 && contact.contactId <= 0) {
            return
        }
        val currentKey = E2eManager.getContactPublicKey(this, contact)
        EditContactKeyDialog(this, currentKey) { newKey ->
            if (newKey.isNullOrBlank()) {
                E2eManager.removeContactPublicKey(this, contact)
                E2eManager.clearSharedSecret(this, threadId)
                E2eManager.setThreadEncrypted(this, threadId, false)
            } else if (E2eManager.useKey(this, threadId, newKey)) {
                E2eManager.storeContactPublicKey(this, contact, newKey)
            } else {
                toast(R.string.e2e_invalid_key)
                return@EditContactKeyDialog
            }
            refreshMenuItems()
            toast(R.string.e2e_contact_key_saved)
        }
    }

    /** Asks about a changed key or mesh address. Closing the dialog keeps the old one and asks again the next time. */
    private fun askAboutChangedIdentity() {
        val contact = participants.singleOrNull() ?: return
        if (isRecycleBin || isFinishing || isDestroyed || changedIdentityDialog?.isShowing == true) {
            return
        }

        val key = E2eManager.getUnconfirmedKey(this, threadId)
        val securityCode = key?.let { E2eManager.getSecurityCode(it.publicKey) }
        if (key != null && securityCode != null && shownChangedIdentities.add(key.publicKey)) {
            showChangedIdentityDialog(
                identity = key.publicKey,
                titleId = R.string.e2e_new_key_title,
                message = getString(R.string.e2e_new_key_message, contact.name, securityCode),
                useNewId = R.string.e2e_use_new_key,
                keepOldId = R.string.e2e_keep_old_key,
                useNew = {
                    if (E2eManager.useKey(this, threadId, key.publicKey, key.receivedAtSeconds)) {
                        E2eManager.storeContactPublicKey(this, contact, key.publicKey)
                        // The other phone may have lost our key, for example after a reinstallation.
                        sendKeyExchange()
                        refreshMessages()
                    }
                },
                keepOld = {
                    E2eManager.discardUnconfirmedKey(this, threadId)
                    if (key.publicKey == differentContactKey) {
                        rejectContactKey(key.publicKey)
                    }
                }
            )
            return
        }

        val contactKey = differentContactKey?.takeUnless { E2eManager.isKeyInUse(this, threadId, it) }
        val contactKeyCode = contactKey?.let { E2eManager.getSecurityCode(it) }
        if (contactKey != null && contactKeyCode != null && shownChangedIdentities.add(contactKey)) {
            val codeInUse = E2eManager.getKeyInUse(this, threadId)?.let { E2eManager.getSecurityCode(it) }
                ?: getString(R.string.e2e_security_code_unknown)
            showChangedIdentityDialog(
                identity = contactKey,
                titleId = R.string.e2e_different_key_title,
                message = getString(R.string.e2e_different_key_message, contact.name, contactKeyCode, codeInUse),
                useNewId = R.string.e2e_use_saved_key,
                keepOldId = R.string.e2e_keep_key_in_use,
                useNew = {
                    if (E2eManager.useKey(this, threadId, contactKey)) {
                        sendKeyExchange()
                        refreshMessages()
                    }
                },
                keepOld = { rejectContactKey(contactKey) }
            )
            return
        }

        val meshAddress = MeshDiscoveryManager.getUnconfirmedAddress(this, threadId)
        if (meshAddress != null && shownChangedIdentities.add(meshAddress)) {
            showChangedIdentityDialog(
                identity = meshAddress,
                titleId = R.string.mesh_new_address_title,
                message = getString(R.string.mesh_new_address_message, contact.name, meshAddress),
                useNewId = R.string.mesh_use_new_address,
                keepOldId = R.string.mesh_keep_old_address,
                useNew = {
                    val number = contact.phoneNumbers.firstOrNull()?.value.orEmpty()
                    MeshDiscoveryManager.discardUnconfirmedAddress(this, threadId)
                    ensureBackgroundThread {
                        MeshDiscoveryManager.useAddress(this, number, meshAddress)
                        runOnUiThread { refreshMenuItems() }
                    }
                },
                keepOld = { MeshDiscoveryManager.discardUnconfirmedAddress(this, threadId) }
            )
        }
    }

    private fun rejectContactKey(publicKey: String) {
        E2eManager.rejectContactKey(this, threadId, publicKey)
        differentContactKey = null
    }

    private fun showChangedIdentityDialog(
        identity: String,
        titleId: Int,
        message: String,
        useNewId: Int,
        keepOldId: Int,
        useNew: () -> Unit,
        keepOld: () -> Unit,
    ) {
        val messageView = MyTextView(this).apply {
            text = message
            setTextIsSelectable(true)
            setPadding(resources.getDimensionPixelSize(org.fossify.commons.R.dimen.big_margin))
        }
        getAlertDialogBuilder()
            .setPositiveButton(useNewId) { _, _ ->
                useNew()
                shownChangedIdentities.remove(identity)
            }
            .setNegativeButton(keepOldId) { _, _ ->
                keepOld()
                shownChangedIdentities.remove(identity)
            }
            .setOnDismissListener {
                changedIdentityDialog = null
                refreshMenuItems()
                askAboutChangedIdentity()
            }
            .apply {
                setupDialogStuff(ScrollView(this@ThreadActivity).apply { addView(messageView) }, this, titleId) {
                    changedIdentityDialog = it
                }
            }
    }

    private fun handleActivityResult(requestCode: Int, resultCode: Int, resultData: Intent?) {
        if (resultCode != Activity.RESULT_OK) return
        if (requestCode == WALLET_SEND_TOKEN_INTENT || requestCode == WALLET_RESPOND_REQUEST_INTENT) {
            val token = resultData?.getStringExtra(EXTRA_WALLET_TOKEN_TEXT)?.trim().orEmpty()
            if (token.isNotBlank()) {
                sendWalletProtocolToken(token)
            } else {
                showErrorToast(getString(org.fossify.commons.R.string.unknown_error_occurred))
            }
            return
        }
        val data = resultData?.data
        messageToResend = null

        if (requestCode == CAPTURE_PHOTO_INTENT && capturedImageUri != null) {
            addAttachment(capturedImageUri!!)
        } else if (data != null) {
            when (requestCode) {
                CAPTURE_VIDEO_INTENT,
                PICK_DOCUMENT_INTENT,
                CAPTURE_AUDIO_INTENT,
                PICK_PHOTO_INTENT,
                PICK_VIDEO_INTENT -> addAttachment(data)

                PICK_CONTACT_INTENT -> addContactAttachment(data)
                PICK_SAVE_FILE_INTENT -> saveAttachments(resultData)
                PICK_SAVE_DIR_INTENT -> saveAttachments(resultData)
            }
        }
    }

    private fun sendWalletProtocolToken(token: String) {
        val cleanToken = token.trim()
        if (cleanToken.isBlank()) {
            showErrorToast(getString(org.fossify.commons.R.string.unknown_error_occurred))
            return
        }

        // Wallet protocol replies should be sent as plain text only.
        getAttachmentsAdapter()?.clear()
        binding.messageHolder.threadTypeMessage.setText("")

        val addresses = participants.getAddresses()
        val meshDestination = addresses.firstOrNull { LxmfAddress.isMeshLike(it) }
            ?.let { LxmfAddress.normalize(it) }
        val hasNonMeshAddress = addresses.any { !LxmfAddress.isMeshLike(it) }
        val shouldUseMesh = isMeshThread() || !hasNonMeshAddress

        if (shouldUseMesh) {
            if (meshDestination.isNullOrBlank()) {
                showErrorToast(getString(R.string.mesh_invalid_address))
                return
            }
            sendMeshMessageToAddress(
                destination = meshDestination,
                text = cleanToken,
                allowFallback = false,
                fallbackNumber = null
            )
            return
        }

        val subscriptionId = availableSIMCards.getOrNull(currentSIMCardIndex)?.subscriptionId
            ?: SmsManager.getDefaultSmsSubscriptionId()
        sendNormalMessage(cleanToken, subscriptionId)
    }

    private fun setupCachedMessages(callback: () -> Unit) {
        ensureBackgroundThread {
            // For mesh threads we may be opening a brand new conversation (no messages yet).
            // Ensure it exists before we try resolving participants via conversationsDB.
            if (conversation == null) {
                conversation = conversationsDB.getConversationWithThreadId(threadId)
            }
            if (conversation == null && LxmfAddress.isMeshThreadId(threadId)) {
                val addressFromIntent = intent.getStringExtra(THREAD_NUMBER)
                if (!addressFromIntent.isNullOrBlank() && LxmfAddress.isMeshAddress(addressFromIntent)) {
                    conversation = LxmfStore.ensureConversation(this, addressFromIntent)
                }
            }

            messages = try {
                if (isRecycleBin) {
                    messagesDB.getThreadMessagesFromRecycleBin(threadId)
                } else {
                    if (config.useRecycleBin) {
                        messagesDB.getNonRecycledThreadMessages(threadId)
                    } else {
                        messagesDB.getThreadMessages(threadId)
                    }
                }
            } catch (e: Exception) {
                emptyList()
            }
            // The recycle bin does not load more messages later.
            if (messages.size > THREAD_INITIAL_LOAD_LIMIT && !isRecycleBin) {
                messages = messages.takeLast(THREAD_INITIAL_LOAD_LIMIT)
            }
            messages = messages.map { message ->
                val displayResult = E2eManager.getDisplayResult(this, message.threadId, message.body, message.date.toLong())
                if (displayResult.shouldPersist && displayResult.body != message.body) {
                    messagesDB.updateBody(message.id, message.isMMS, displayResult.body)
                }
                message.copy(body = displayResult.body)
            }
            clearExpiredScheduledMessages(threadId, messages)
            messages = messages
                .filterNot { it.isScheduled && it.millis() < System.currentTimeMillis() }
                .toSortedMessages()
            if (messages.size > MESSAGES_LIMIT && !isRecycleBin) {
                messages = messages.takeLast(MESSAGES_LIMIT)
            }

            setupParticipants()
            setupAdapter()

            runOnUiThread {
                if (messages.isEmpty() && !isSpecialNumber()) {
                    window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
                    binding.messageHolder.threadTypeMessage.requestFocus()
                }

                setupThreadTitle()
                setupSIMSelector()
                updateMessageType()
                callback()
            }
        }
    }

    private fun setupThread(callback: () -> Unit) {
        if (conversation == null && isLaunchedFromShortcut) {
            if (isTaskRoot) {
                Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    startActivity(this)
                }
            }
            finish()
            return
        }
        if (!isRecycleBin) {
            val lastSync = threadSyncTimes[threadId] ?: 0L
            val now = SystemClock.elapsedRealtime()
            if (messages.isNotEmpty() && participants.isNotEmpty() && now - lastSync < THREAD_SYNC_COOLDOWN_MS) {
                runOnUiThread { callback() }
                return
            }
        }
        val privateCursor = getMyContactsCursor(favoritesOnly = false, withPhoneNumbersOnly = true)
        ensureBackgroundThread {
            privateContacts = MyContactsContentProvider.getSimpleContacts(this, privateCursor)

            val cachedMessagesCode = messages.hashCode()
            if (!isRecycleBin) {
                messages = getMessages(threadId)
                if (config.useRecycleBin) {
                    val recycledMessages = messagesDB.getThreadMessagesFromRecycleBin(threadId)
                    messages = messages.filterNotInByKey(recycledMessages) { it.getStableId() }
                }
                messages = messages.toSortedMessages()
            }

            val providerParticipantsChanged = reconcileProviderParticipants()
            val hasParticipantWithoutName = participants.any { contact ->
                contact.phoneNumbers.map { it.normalizedNumber }.contains(contact.name)
            }

            try {
                if (canReuseLoadedThread(providerParticipantsChanged, cachedMessagesCode, hasParticipantWithoutName)) {
                    setupAdapter()
                    runOnUiThread { callback() }
                    return@ensureBackgroundThread
                }
            } catch (ignored: Exception) {
            }

            setupParticipants()

            // check if no participant came from a privately stored contact in Simple Contacts
            if (privateContacts.isNotEmpty()) {
                val senderNumbersToReplace = HashMap<String, String>()
                participants.filter { it.doesHavePhoneNumber(it.name) }.forEach { participant ->
                    privateContacts.firstOrNull { it.doesHavePhoneNumber(participant.phoneNumbers.first().normalizedNumber) }
                        ?.apply {
                            senderNumbersToReplace[participant.phoneNumbers.first().normalizedNumber] =
                                name
                            participant.name = name
                            participant.photoUri = photoUri
                        }
                }

                messages.forEach { message ->
                    if (senderNumbersToReplace.keys.contains(message.senderName)) {
                        message.senderName = senderNumbersToReplace[message.senderName]!!
                    }
                }
            }

            if (participants.isEmpty()) {
                val name = intent.getStringExtra(THREAD_TITLE) ?: ""
                val numbers = getPhoneNumbersFromIntent()
                if (numbers.isEmpty()) {
                    toast(org.fossify.commons.R.string.unknown_error_occurred)
                    finish()
                    return@ensureBackgroundThread
                }

                numbers.forEachIndexed { index, number ->
                    // Upstream uses number.hashCode() here. The fork's E2E code treats a positive
                    // rawId/contactId as a saved contact, so keep 0 for one number and use distinct
                    // negative ids for a group.
                    val placeholderId = if (numbers.size == 1) 0 else -(index + 1)
                    val phoneNumber = PhoneNumber(number, 0, "", number)
                    val contact = SimpleContact(
                        rawId = placeholderId,
                        contactId = placeholderId,
                        name = if (numbers.size == 1) name.ifBlank { number } else number,
                        photoUri = "",
                        phoneNumbers = arrayListOf(phoneNumber),
                        birthdays = ArrayList(),
                        anniversaries = ArrayList()
                    )
                    participants.add(contact)
                }
            }

            if (!isRecycleBin) {
                messages.chunked(30).forEach { currentMessages ->
                    messagesDB.insertMessages(*currentMessages.toTypedArray())
                }
            }

            setupAdapter()
            runOnUiThread {
                threadSyncTimes[threadId] = SystemClock.elapsedRealtime()
                setupThreadTitle()
                setupSIMSelector()
                callback()
            }
        }
    }

    private fun canReuseLoadedThread(
        providerParticipantsChanged: Boolean,
        cachedMessagesCode: Int,
        hasParticipantWithoutName: Boolean,
    ): Boolean {
        if (providerParticipantsChanged || participants.isEmpty() || hasParticipantWithoutName) {
            return false
        }

        return messages.hashCode() == cachedMessagesCode
    }

    private fun getOrCreateThreadAdapter(): ThreadAdapter {
        var currAdapter = binding.threadMessagesList.adapter
        if (currAdapter == null) {
            binding.threadMessagesList.itemAnimator = null
            binding.threadMessagesList.setItemViewCacheSize(0)
            currAdapter = ThreadAdapter(
                activity = this,
                recyclerView = binding.threadMessagesList,
                itemClick = { handleItemClick(it) },
                isRecycleBin = isRecycleBin,
                deleteMessages = { messages, toRecycleBin, fromRecycleBin ->
                    deleteMessages(
                        messages,
                        toRecycleBin,
                        fromRecycleBin
                    )
                }
            )

            binding.threadMessagesList.adapter = currAdapter
        }
        return currAdapter as ThreadAdapter
    }

    private fun setupAdapter() {
        val latestThreadItems = getThreadItems()

        runOnUiThread {
            threadItems = latestThreadItems
            refreshMenuItems()
            val layoutManager = LinearLayoutManager(this).apply {
                stackFromEnd = true
            }
            binding.threadMessagesList.layoutManager = layoutManager
            val existingAdapter = binding.threadMessagesList.adapter as? ThreadAdapter
            val lastPosition = existingAdapter?.itemCount?.minus(1) ?: -1
            val lastVisiblePosition = layoutManager.findLastVisibleItemPosition()
            val shouldScrollToBottom =
                existingAdapter?.currentList?.lastOrNull() != latestThreadItems.lastOrNull() &&
                    lastPosition != -1 &&
                    lastPosition - lastVisiblePosition == 1

            val adapter = ThreadAdapter(
                activity = this,
                recyclerView = binding.threadMessagesList,
                itemClick = { handleItemClick(it) },
                isRecycleBin = isRecycleBin,
                deleteMessages = { messages, toRecycleBin, fromRecycleBin ->
                    deleteMessages(messages, toRecycleBin, fromRecycleBin)
                }
            )
            binding.threadMessagesList.adapter = null
            binding.threadMessagesList.setRecycledViewPool(RecyclerView.RecycledViewPool())
            binding.threadMessagesList.swapAdapter(adapter, true)
            updateReactionMap(adapter)
            adapter.updateMessages(latestThreadItems, if (shouldScrollToBottom) lastPosition else -1)
        }

        SimpleContactsHelper(this).getAvailableContacts(false) { contacts ->
            contacts.addAll(privateContacts)
            runOnUiThread {
                val adapter = AutoCompleteTextViewAdapter(this, contacts)
                binding.addContactOrNumber.setAdapter(adapter)
                binding.addContactOrNumber.imeOptions = EditorInfo.IME_ACTION_NEXT
                binding.addContactOrNumber.setOnItemClickListener { _, _, position, _ ->
                    val currContacts =
                        (binding.addContactOrNumber.adapter as AutoCompleteTextViewAdapter).resultList
                    val selectedContact = currContacts[position]
                    maybeShowNumberPickerDialog(selectedContact.phoneNumbers) { phoneNumber ->
                        val contactWithSelectedNumber = selectedContact.copy(
                            phoneNumbers = arrayListOf(phoneNumber)
                        )
                        addSelectedContact(contactWithSelectedNumber)
                    }
                }

                binding.addContactOrNumber.onTextChangeListener {
                    binding.confirmInsertedNumber.beVisibleIf(it.length > 2)
                }
            }
        }

        runOnUiThread {
            binding.confirmInsertedNumber.setOnClickListener {
                val number = binding.addContactOrNumber.value
                val phoneNumber = PhoneNumber(number, 0, "", number)
                val contact = SimpleContact(
                    rawId = number.hashCode(),
                    contactId = number.hashCode(),
                    name = number,
                    photoUri = "",
                    phoneNumbers = arrayListOf(phoneNumber),
                    birthdays = ArrayList(),
                    anniversaries = ArrayList()
                )
                addSelectedContact(contact)
            }
        }
    }

    private fun scrollToBottom() {
        val position = getOrCreateThreadAdapter().currentList.lastIndex
        if (position >= 0) {
            binding.threadMessagesList.smoothScrollToPosition(position)
        }
    }

    private fun setupScrollListener() {
        binding.threadMessagesList.onScroll(
            onScrolled = { dx, dy ->
                tryLoadMoreMessages()
                val layoutManager = binding.threadMessagesList.layoutManager as LinearLayoutManager
                val lastVisibleItemPosition = layoutManager.findLastCompletelyVisibleItemPosition()
                val isCloseToBottom =
                    lastVisibleItemPosition >= getOrCreateThreadAdapter().itemCount - SCROLL_TO_BOTTOM_FAB_LIMIT
                val fab = binding.scrollToBottomFab
                if (isCloseToBottom) fab.hide() else fab.show()
            },
            onScrollStateChanged = { newState ->
                if (newState == RecyclerView.SCROLL_STATE_IDLE) tryLoadMoreMessages()
            }
        )
    }

    private fun handleItemClick(any: Any) {
        if (any is Message && suppressReactionDismissForClick) {
            suppressReactionDismissForClick = false
            return
        }
        suppressReactionDismissForClick = false
        dismissReactionPicker()
        when {
            any is Message && any.isScheduled -> showScheduledMessageInfo(any)
            any is ThreadError -> {
                binding.messageHolder.threadTypeMessage.setText(any.messageText)
                messageToResend = any
            }
        }
    }

    private fun deleteMessages(
        messagesToRemove: List<Message>,
        toRecycleBin: Boolean,
        fromRecycleBin: Boolean,
    ) {
        val messagesToRemoveSet = messagesToRemove.toSet()
        val deletePosition = threadItems.indexOf(messagesToRemove.first())
        messages = messages.toSortedMessages()
            .filterNot { it in messagesToRemoveSet }
        val latestThreadItems = getThreadItems()
        val hasMessages = messages.isNotEmpty()

        runOnUiThread {
            messagesToRemove.forEach { message ->
                message.attachment?.attachments?.forEach { AudioPlayerManager.release(it.getUri()) }
            }
            threadItems = latestThreadItems
            if (!hasMessages) {
                finish()
            } else {
                getOrCreateThreadAdapter().apply {
                    updateReactionMap(this)
                    updateMessages(latestThreadItems, scrollPosition = deletePosition)
                    finishActMode()
                }
            }
        }

        messagesToRemove.forEach { message ->
            val messageId = message.id
            if (message.isScheduled) {
                deleteScheduledMessage(messageId)
                cancelScheduleSendPendingIntent(messageId)
            } else {
                if (toRecycleBin) {
                    moveMessageToRecycleBin(messageId, message.isMMS)
                } else if (fromRecycleBin) {
                    restoreMessageFromRecycleBin(messageId, message.isMMS)
                } else {
                    deleteMessage(messageId, message.isMMS)
                }
            }
        }
        updateLastConversationMessage(threadId)

        // move all scheduled messages to a temporary thread when there are no real messages left
        if (messages.isNotEmpty() && messages.all { it.isScheduled }) {
            val scheduledMessage = messages.last()
            val fakeThreadId = generateRandomId()
            createTemporaryThread(scheduledMessage, fakeThreadId, conversation)
            updateScheduledMessagesThreadId(messages, fakeThreadId)
            threadId = fakeThreadId
        }
    }

    private fun jumpToMessage(messageId: Long) {
        if (messages.any { it.id == messageId }) {
            val index = threadItems.indexOfFirst { (it as? Message)?.id == messageId }
            if (index != -1) binding.threadMessagesList.smoothScrollToPosition(index)
            return
        }

        ensureBackgroundThread {
            if (loadingOlderMessages) return@ensureBackgroundThread
            loadingOlderMessages = true
            isJumpingToMessage = true

            var cutoff = messages.toSortedMessages().firstOrNull()?.date ?: Int.MAX_VALUE
            var found = false
            var loops = 0

            // not the best solution, but this will do for now.
            while (!found && !allMessagesFetched) {
                if (fetchOlderMessages(cutoff).isEmpty() || loops >= 1000) break
                val messageSnapshot = messages.toSortedMessages()
                cutoff = messageSnapshot.first().date
                found = messageSnapshot.any { it.id == messageId }
                loops++
            }

            val latestThreadItems = getThreadItems()
            runOnUiThread {
                threadItems = latestThreadItems
                loadingOlderMessages = false
                val index = latestThreadItems.indexOfFirst { (it as? Message)?.id == messageId }
                getOrCreateThreadAdapter().apply {
                    updateReactionMap(this)
                }.updateMessages(
                    newMessages = latestThreadItems, scrollPosition = index, smoothScroll = true
                )
                isJumpingToMessage = false
            }
        }
    }

    private fun tryLoadMoreMessages() {
        if (isJumpingToMessage) return
        val layoutManager = binding.threadMessagesList.layoutManager as LinearLayoutManager
        if (layoutManager.findFirstVisibleItemPosition() <= PREFETCH_THRESHOLD) {
            loadMoreMessages()
        }
    }

    private fun loadMoreMessages() {
        val messageSnapshot = messages.toSortedMessages()
        if (messageSnapshot.isEmpty() || allMessagesFetched || loadingOlderMessages) return
        loadingOlderMessages = true
        val cutoff = messageSnapshot.first().date
        ensureBackgroundThread {
            fetchOlderMessages(cutoff)
            val latestThreadItems = getThreadItems()
            runOnUiThread {
                threadItems = latestThreadItems
                loadingOlderMessages = false
                getOrCreateThreadAdapter().apply {
                    updateReactionMap(this)
                }.updateMessages(latestThreadItems)
            }
        }
    }

    private fun fetchOlderMessages(cutoff: Int): List<Message> {
        val messageSnapshot = messages.toSortedMessages()
        val recycledMessages = if (config.useRecycleBin) {
            messagesDB.getThreadMessagesFromRecycleBin(threadId)
        } else {
            emptyList()
        }

        var olderThan = cutoff
        while (!isRecycleBin) {
            val page = getMessages(threadId, olderThan).filterNotInByKey(messageSnapshot) { it.getStableId() }
            val older = page.filterNotInByKey(recycledMessages) { it.getStableId() }
            if (older.isNotEmpty()) {
                messages = (older + messageSnapshot).toSortedMessages()
                return older
            }

            // Go on when all of them are in the recycle bin.
            val oldestDate = page.minOfOrNull { it.date } ?: break
            if (oldestDate >= olderThan) break
            olderThan = oldestDate
        }

        allMessagesFetched = true
        return emptyList()
    }

    private fun loadConversation() {
        handlePermission(PERMISSION_READ_PHONE_STATE) { granted ->
            if (granted) {
                setupButtons()
                setupConversation()
                setupCachedMessages {
                    setupScrollListener()
                    deferThreadRefresh()
                }
            } else {
                finish()
            }
        }
    }

    private fun deferThreadRefresh() {
        if (hasDeferredThreadRefresh) {
            return
        }
        hasDeferredThreadRefresh = true
        binding.threadMessagesList.post {
            setupThread {
                val searchedMessageId = intent.getLongExtra(SEARCHED_MESSAGE_ID, -1L)
                intent.removeExtra(SEARCHED_MESSAGE_ID)
                if (searchedMessageId != -1L) {
                    jumpToMessage(searchedMessageId)
                }
                maybeTriggerIntentAutoSend()
                askAboutChangedIdentity()
            }
        }
    }

    private fun maybeTriggerIntentAutoSend() {
        if (hasIntentAutoSendTriggered || !intent.getBooleanExtra(THREAD_AUTO_SEND, false)) {
            return
        }
        hasIntentAutoSendTriggered = true
        intent.removeExtra(THREAD_AUTO_SEND)
        val hasTypedText = binding.messageHolder.threadTypeMessage.value.isNotBlank()
        val hasAttachment = getAttachmentSelections().isNotEmpty()
        if (!hasTypedText && !hasAttachment) {
            return
        }
        binding.messageHolder.threadTypeMessage.post {
            sendMessage()
        }
    }

    private fun setupConversation() {
        ensureBackgroundThread {
            conversation = conversationsDB.getConversationWithThreadId(threadId)
        }
    }

    private fun setupButtons() = binding.apply {
        updateTextColors(threadHolder)
        val textColor = getProperTextColor()

        binding.messageHolder.apply {
            threadSendMessage.setTextColor(textColor)
            threadSendMessage.compoundDrawables.forEach {
                it?.applyColorFilter(textColor)
            }

            confirmManageContacts.applyColorFilter(textColor)
            threadAddAttachment.applyColorFilter(textColor)

            val properPrimaryColor = getProperPrimaryColor()
            threadMessagesFastscroller.updateColors(properPrimaryColor)

            threadCharacterCounter.beVisibleIf(config.showCharacterCounter)
            threadCharacterCounter.setTextSize(TypedValue.COMPLEX_UNIT_PX, getTextSize())

            threadTypeMessage.setTextSize(TypedValue.COMPLEX_UNIT_PX, getTextSize())
            (threadTypeMessage as? RichContentEditText)?.onCommitContent = { uri, mimeType ->
                handleCommittedContent(uri, mimeType)
            }
            threadSendMessage.setOnClickListener {
                sendMessage()
            }

            threadSendMessage.setOnLongClickListener {
                if (!isScheduledMessage && !isMeshThread()) {
                    launchScheduleSendDialog()
                }
                true
            }

            threadSendMessage.isClickable = false
            threadTypeMessage.onTextChangeListener {
                messageToResend = null
                checkSendMessageAvailability()
                val messageString = if (config.useSimpleCharacters) {
                    it.normalizeString()
                } else {
                    it
                }
                val messageLength = SmsMessage.calculateLength(messageString, false)
                @SuppressLint("SetTextI18n")
                threadCharacterCounter.text = "${messageLength[2]}/${messageLength[0]}"
            }

            // Mesh threads support attachments (sent via Reticulum/LXMF resources), so keep the same "+" UX
            // as SMS/MMS threads.

            if (config.sendOnEnter) {
                threadTypeMessage.inputType = EditorInfo.TYPE_TEXT_FLAG_CAP_SENTENCES
                threadTypeMessage.imeOptions = EditorInfo.IME_ACTION_SEND
                threadTypeMessage.setOnEditorActionListener { _, action, _ ->
                    if (action == EditorInfo.IME_ACTION_SEND) {
                        dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
                        return@setOnEditorActionListener true
                    }
                    false
                }

                threadTypeMessage.setOnKeyListener { _, keyCode, event ->
                    if (keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_UP) {
                        sendMessage()
                        return@setOnKeyListener true
                    }
                    false
                }
            }

            confirmManageContacts.setOnClickListener {
                hideKeyboard()
                threadAddContacts.beGone()

                val numbers = HashSet<String>()
                participants.forEach { contact ->
                    contact.phoneNumbers.forEach {
                        numbers.add(it.normalizedNumber)
                    }
                }

                val newThreadId = getThreadId(numbers)
                if (threadId != newThreadId) {
                    hideKeyboard()
                    Intent(this@ThreadActivity, ThreadActivity::class.java).apply {
                        putExtra(THREAD_ID, newThreadId)
                        putExtra(THREAD_NUMBER, Gson().toJson(numbers))
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                        startActivity(this)
                    }
                }
            }

            threadTypeMessage.setText(intent.getStringExtra(THREAD_TEXT))
            threadAddAttachment.setOnClickListener {
                if (attachmentPickerHolder.isVisible()) {
                    isAttachmentPickerVisible = false
                    hideAttachmentPicker()
                    window.insetsController(binding.messageHolder.threadTypeMessage)
                        .show(WindowInsetsCompat.Type.ime())
                } else {
                    isAttachmentPickerVisible = true
                    showAttachmentPicker()
                    window.insetsController(binding.messageHolder.threadTypeMessage)
                        .hide(WindowInsetsCompat.Type.ime())
                }
                binding.messageHolder.threadTypeMessage.requestApplyInsets()
            }

            if (intent.extras?.containsKey(THREAD_ATTACHMENT_URI) == true) {
                val uri = intent.getStringExtra(THREAD_ATTACHMENT_URI)!!.toUri()
                addAttachment(uri)
            } else if (intent.extras?.containsKey(THREAD_ATTACHMENT_URIS) == true) {
                IntentCompat.getParcelableArrayListExtra(intent, THREAD_ATTACHMENT_URIS, Uri::class.java)?.forEach {
                    addAttachment(it)
                }
            }
            scrollToBottomFab.setOnClickListener {
                scrollToBottom()
            }
            scrollToBottomFab.backgroundTintList = ColorStateList.valueOf(getBottomBarColor())
            scrollToBottomFab.applyColorFilter(textColor)
        }

        setupScheduleSendUi()
    }

    private fun askForExactAlarmPermissionIfNeeded(callback: () -> Unit = {}) {
        if (isSPlus()) {
            val alarmManager: AlarmManager = getSystemService(ALARM_SERVICE) as AlarmManager
            if (alarmManager.canScheduleExactAlarms()) {
                callback()
            } else {
                PermissionRequiredDialog(
                    activity = this,
                    textId = org.fossify.commons.R.string.allow_alarm_scheduled_messages,
                    positiveActionCallback = {
                        openRequestExactAlarmSettings(packageName)
                    },
                )
            }
        } else {
            callback()
        }
    }

    private fun hasOnlyScheduledMessages(): Boolean {
        return messages.isNotEmpty() && messages.all { it.isScheduled }
    }

    private fun getProviderThreadParticipants(): ArrayList<SimpleContact>? {
        // Mesh threads have no telephony thread to read participants from.
        if (isRecycleBin || threadId <= 0L || hasOnlyScheduledMessages() || isMeshThread()) {
            return null
        }

        return getThreadParticipants(threadId, null).takeIf { it.isNotEmpty() }
    }

    private fun reconcileProviderParticipants(): Boolean {
        val providerParticipants = getProviderThreadParticipants() ?: return false
        val participantsChanged = participants.getAddresses() != providerParticipants.getAddresses()
        participants = providerParticipants

        if (participantsChanged) {
            runOnUiThread {
                maybeDisableShortCodeReply()
            }
        }

        return participantsChanged
    }

    private fun setupParticipants() {
        if (participants.isEmpty()) {
            participants = if (messages.isEmpty()) {
                val intentNumbers = getPhoneNumbersFromIntent()
                val participants = getThreadParticipants(threadId, null)
                fixParticipantNumbers(participants, intentNumbers)
            } else {
                getProviderThreadParticipants() ?: messages.first().participants
            }
            runOnUiThread {
                maybeDisableShortCodeReply()
            }
        }
        participants.firstOrNull()?.let { contact ->
            E2eManager.ensureSharedSecretFromContact(this, threadId, contact)
        }
        differentContactKey = participants.singleOrNull()?.let { contact ->
            E2eManager.getDifferentContactKey(this, threadId, contact)
        }
        lookUpMeshContact()
    }

    private fun isMeshThread(): Boolean {
        if (LxmfAddress.isMeshThreadId(threadId)) return true
        val intentNumber = intent.getStringExtra(THREAD_NUMBER)
        if (!intentNumber.isNullOrBlank() && LxmfAddress.isMeshAddress(intentNumber)) return true
        val conversationNumber = conversation?.phoneNumber
        if (!conversationNumber.isNullOrBlank() && LxmfAddress.isMeshAddress(conversationNumber)) return true
        return participants.any { contact ->
            contact.phoneNumbers.firstOrNull()?.value?.let { LxmfAddress.isMeshAddress(it) } == true
        }
    }

    private fun isSpecialNumber(): Boolean {
        val addresses = participants.getAddresses()
        return addresses.any { isShortCodeWithLetters(it) }
    }

    private fun maybeDisableShortCodeReply() {
        if (isSpecialNumber() && !isRecycleBin) {
            currentFocus?.clearFocus()
            hideKeyboard()
            binding.messageHolder.threadTypeMessage.text?.clear()
            binding.messageHolder.root.beGone()
            binding.shortCodeHolder.root.beVisible()
            val textColor = getProperTextColor()
            binding.shortCodeHolder.replyDisabledText.setTextColor(textColor)
            binding.shortCodeHolder.replyDisabledInfo.apply {
                applyColorFilter(textColor)
                setOnClickListener {
                    InvalidNumberDialog(
                        activity = this@ThreadActivity,
                        text = getString(R.string.invalid_short_code_desc)
                    )
                }
                tooltipText = getString(org.fossify.commons.R.string.more_info)
            }
        }
    }

    /** Asks the mesh where this contact is, because the first message would fail while the app is still looking. */
    private fun lookUpMeshContact() {
        if (participants.size != 1 || !RnsNode.isRunning()) return
        ensureBackgroundThread {
            val address = if (isMeshThread()) {
                participants.getAddresses().firstOrNull()
            } else {
                MeshDiscoveryManager.getMeshAddressForContact(this, participants.first())
            }
            val hash = address?.let { LxmfAddress.decode(LxmfAddress.normalize(it)) } ?: return@ensureBackgroundThread
            RnsNode.requestPath(hash)
        }
    }

    private fun setupThreadTitle() {
        val title = conversation?.title
        binding.threadToolbar.title = if (!title.isNullOrEmpty()) {
            title
        } else {
            participants.getThreadTitle()
        }
    }

    @SuppressLint("MissingPermission")
    private fun setupSIMSelector() {
        if (isMeshThread()) {
            binding.messageHolder.threadSelectSimIcon.beGone()
            binding.messageHolder.threadSelectSimNumber.beGone()
            return
        }
        val availableSIMs = subscriptionManagerCompat().activeSubscriptionInfoList ?: return
        if (availableSIMs.size > 1) {
            availableSIMs.forEachIndexed { index, subscriptionInfo ->
                var label = subscriptionInfo.displayName?.toString() ?: ""
                val simNumber = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    subscriptionManagerCompat().getPhoneNumber(subscriptionInfo.subscriptionId)
                } else {
                    @Suppress("DEPRECATION")
                    subscriptionInfo.number
                }
                if (!simNumber.isNullOrEmpty()) {
                    label += " ($simNumber)"
                }
                val simCard = SIMCard(index + 1, subscriptionInfo.subscriptionId, label)
                availableSIMCards.add(simCard)
            }

            val numbers = ArrayList<String>()
            participants.forEach { contact ->
                contact.phoneNumbers.forEach {
                    numbers.add(it.normalizedNumber)
                }
            }

            if (numbers.isEmpty()) {
                return
            }

            currentSIMCardIndex = getProperSimIndex(availableSIMs, numbers)
            binding.messageHolder.threadSelectSimIcon.applyColorFilter(getProperTextColor())
            binding.messageHolder.threadSelectSimIcon.beVisible()
            binding.messageHolder.threadSelectSimNumber.beVisible()

            if (availableSIMCards.isNotEmpty()) {
                binding.messageHolder.threadSelectSimIcon.setOnClickListener {
                    currentSIMCardIndex = (currentSIMCardIndex + 1) % availableSIMCards.size
                    val currentSIMCard = availableSIMCards[currentSIMCardIndex]
                    @SuppressLint("SetTextI18n")
                    binding.messageHolder.threadSelectSimNumber.text = currentSIMCard.id.toString()
                    val currentSubscriptionId = currentSIMCard.subscriptionId
                    numbers.forEach {
                        config.saveUseSIMIdAtNumber(it, currentSubscriptionId)
                    }
                    toast(currentSIMCard.label)
                }
            }

            binding.messageHolder.threadSelectSimNumber.setTextColor(
                getProperTextColor().getContrastColor()
            )
            try {
                @SuppressLint("SetTextI18n")
                binding.messageHolder.threadSelectSimNumber.text =
                    (availableSIMCards[currentSIMCardIndex].id).toString()
            } catch (e: Exception) {
                showErrorToast(e)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun getProperSimIndex(
        availableSIMs: MutableList<SubscriptionInfo>,
        numbers: List<String>,
    ): Int {
        val userPreferredSimId = config.getUseSIMIdAtNumber(numbers.first())
        val userPreferredSimIdx =
            availableSIMs.indexOfFirstOrNull { it.subscriptionId == userPreferredSimId }

        val lastMessage = messages.lastOrNull()
        val senderPreferredSimIdx = if (lastMessage?.isReceivedMessage() == true) {
            availableSIMs.indexOfFirstOrNull { it.subscriptionId == lastMessage.subscriptionId }
        } else {
            null
        }

        val defaultSmsSubscriptionId = SmsManager.getDefaultSmsSubscriptionId()
        val systemPreferredSimIdx = if (defaultSmsSubscriptionId >= 0) {
            availableSIMs.indexOfFirstOrNull { it.subscriptionId == defaultSmsSubscriptionId }
        } else {
            null
        }

        return userPreferredSimIdx ?: senderPreferredSimIdx ?: systemPreferredSimIdx ?: 0
    }

    private fun tryBlocking() {
        blockNumber()
    }

    private fun blockNumber() {
        val numbers = participants.getAddresses()
        val numbersString = TextUtils.join(", ", numbers)
        val question = String.format(
            resources.getString(org.fossify.commons.R.string.block_confirmation),
            numbersString
        )

        ConfirmationDialog(this, question) {
            markAsSpamAndBlock(numbers, finishThread = true)
        }
    }

    private fun markAsSpamAndBlock(numbers: List<String>, finishThread: Boolean) {
        if (numbers.isEmpty()) {
            return
        }
        ensureBackgroundThread {
            numbers.forEach { number ->
                val normalized = number.normalizePhoneNumber().trim()
                if (normalized.isNotEmpty()) {
                    config.removeSafeNumber(normalized)
                }
                addBlockedNumber(number)
            }
            messageCategoryCacheDB.insert(
                MessageCategoryCache(
                    threadId = threadId,
                    category = 2,
                    isBlocked = 1,
                    updatedAt = System.currentTimeMillis()
                )
            )
            refreshConversations()
            if (finishThread) {
                finish()
            }
        }
    }

    private fun markAsNotSpam() {
        val numbers = participants.getAddresses()
        ensureBackgroundThread {
            numbers.forEach { number ->
                val normalized = number.normalizePhoneNumber().trim()
                if (normalized.isNotEmpty()) {
                    config.addSafeNumber(normalized)
                }
                removeBlockedNumberCompat(number)
            }
            messageCategoryCacheDB.insert(
                MessageCategoryCache(
                    threadId = threadId,
                    category = 0,
                    isBlocked = 0,
                    updatedAt = System.currentTimeMillis()
                )
            )
            isSpamThread = false
            runOnUiThread {
                binding.threadToolbar.menu.findItem(R.id.mark_as_not_spam)?.isVisible = false
                refreshConversations()
                finish()
            }
        }
    }

    private fun askConfirmDelete() {
        val confirmationMessage = R.string.delete_whole_conversation_confirmation
        ConfirmationDialog(this, getString(confirmationMessage)) {
            ensureBackgroundThread {
                if (isRecycleBin) {
                    emptyMessagesRecycleBinForConversation(threadId)
                } else {
                    deleteConversation(threadId)
                }
                runOnUiThread {
                    refreshConversations()
                    finish()
                }
            }
        }
    }

    private fun askConfirmRestoreAll() {
        ConfirmationDialog(this, getString(R.string.restore_confirmation)) {
            ensureBackgroundThread {
                restoreAllMessagesFromRecycleBinForConversation(threadId)
                runOnUiThread {
                    refreshConversations()
                    finish()
                }
            }
        }
    }

    private fun archiveConversation() {
        ensureBackgroundThread {
            updateConversationArchivedStatus(threadId, true)
            runOnUiThread {
                refreshConversations()
                finish()
            }
        }
    }

    private fun unarchiveConversation() {
        ensureBackgroundThread {
            updateConversationArchivedStatus(threadId, false)
            runOnUiThread {
                refreshConversations()
                finish()
            }
        }
    }

    private fun dialNumber() {
        val address = participants.getAddresses().firstOrNull()
        if (address.isNullOrBlank()) {
            toast(R.string.no_phone_numbers_found)
            return
        }
        dialNumber(address)
    }

    private fun copyNumberToClipboard() {
        val phoneNumber = conversation?.phoneNumber
            ?.ifEmpty { participants.firstOrNull()?.phoneNumbers?.firstOrNull()?.value }
            ?: return
        copyToClipboard(phoneNumber)
    }

    private fun managePeople() {
        if (binding.threadAddContacts.isVisible()) {
            hideKeyboard()
            binding.threadAddContacts.beGone()
        } else {
            showSelectedContacts()
            binding.threadAddContacts.beVisible()
            binding.addContactOrNumber.requestFocus()
            showKeyboard(binding.addContactOrNumber)
        }
    }

    private fun showSelectedContacts() {
        val properPrimaryColor = getProperPrimaryColor()

        val views = ArrayList<View>()
        participants.forEach { contact ->
            ItemSelectedContactBinding.inflate(layoutInflater).apply {
                val selectedContactBg =
                    AppCompatResources.getDrawable(
                        this@ThreadActivity,
                        R.drawable.item_selected_contact_background
                    )
                (selectedContactBg as LayerDrawable).findDrawableByLayerId(R.id.selected_contact_bg)
                    .applyColorFilter(properPrimaryColor)
                selectedContactHolder.background = selectedContactBg

                selectedContactName.text = contact.name
                selectedContactName.setTextColor(properPrimaryColor.getContrastColor())
                selectedContactRemove.applyColorFilter(properPrimaryColor.getContrastColor())

                selectedContactRemove.setOnClickListener {
                    if (contact.rawId != participants.first().rawId) {
                        removeSelectedContact(contact.rawId)
                    }
                }
                views.add(root)
            }
        }
        showSelectedContact(views)
    }

    private fun addSelectedContact(contact: SimpleContact) {
        binding.addContactOrNumber.setText("")
        if (participants.map { it.rawId }.contains(contact.rawId)) {
            return
        }

        participants.add(contact)
        showSelectedContacts()
        updateMessageType()
    }

    private fun markAsUnread() {
        ensureBackgroundThread {
            conversationsDB.markUnread(threadId)
            markThreadMessagesUnread(threadId)
            runOnUiThread {
                finish()
                bus?.post(Events.RefreshConversations())
            }
        }
    }

    private fun addNumberToContact() {
        val phoneNumber =
            participants.firstOrNull()?.phoneNumbers?.firstOrNull()?.normalizedNumber ?: return
        Intent().apply {
            action = Intent.ACTION_INSERT_OR_EDIT
            type = "vnd.android.cursor.item/contact"
            putExtra(KEY_PHONE, phoneNumber)
            MeshContactHelper.addMeshPhoneInsertExtras(this)
            launchActivityIntent(this)
        }
    }

    private fun renameConversation() {
        RenameConversationDialog(this, conversation!!) { title ->
            ensureBackgroundThread {
                conversation = renameConversation(conversation!!, newTitle = title)
                runOnUiThread {
                    setupThreadTitle()
                }
            }
        }
    }

    private fun shouldShowThreadDateTime(
        message: Message,
        prevDateTime: Int,
        prevSIMId: Int,
    ): Boolean {
        val isSentFromDifferentKnownSIM =
            prevSIMId != -1 && message.subscriptionId != -1 && prevSIMId != message.subscriptionId
        return message.date - prevDateTime > MIN_DATE_TIME_DIFF_SECS || isSentFromDifferentKnownSIM
    }

    @SuppressLint("MissingPermission")
    private fun getThreadItems(): List<ThreadItem> {
        if (isFinishing) {
            return emptyList()
        }

        val messageSnapshot = messages.toSortedMessages()
        val items = ArrayList<ThreadItem>()

        val subscriptionIdToSimId = HashMap<Int, String>()
        subscriptionIdToSimId[-1] = "?"
        subscriptionManagerCompat().activeSubscriptionInfoList?.forEachIndexed { index, subscriptionInfo ->
            subscriptionIdToSimId[subscriptionInfo.subscriptionId] = "${index + 1}"
        }

        var prevDateTime = 0
        var prevSIMId = -2
        var hadUnreadItems = false
        val cnt = messageSnapshot.size
        for (i in 0 until cnt) {
            val message = messageSnapshot.getOrNull(i) ?: continue
            // do not show the date/time above every message, only if the difference between the 2 messages is at least MIN_DATE_TIME_DIFF_SECS,
            // or if the message is sent from a different SIM
            if (shouldShowThreadDateTime(message, prevDateTime, prevSIMId)) {
                val simCardID = subscriptionIdToSimId[message.subscriptionId] ?: "?"
                items.add(ThreadDateTime(message.date, simCardID))
                prevDateTime = message.date
            }
            items.add(message)

            if (message.type == Telephony.Sms.MESSAGE_TYPE_FAILED) {
                items.add(ThreadError(message.id, message.isMMS, message.body))
            }

            if (message.type == Telephony.Sms.MESSAGE_TYPE_OUTBOX) {
                items.add(ThreadSending(message.id))
            }

            if (!message.read) {
                hadUnreadItems = true
                markMessageRead(message.id, message.isMMS)
                conversationsDB.markRead(threadId)
            }

            if (i == cnt - 1 && (message.type == Telephony.Sms.MESSAGE_TYPE_SENT)) {
                items.add(
                    ThreadSent(
                        messageId = message.id,
                        delivered = message.status == Telephony.Sms.STATUS_COMPLETE
                    )
                )
            }
            prevSIMId = message.subscriptionId
        }

        if (hadUnreadItems) {
            bus?.post(Events.RefreshConversations())
        }

        return items
    }

    private fun updateReactionMap(adapter: ThreadAdapter) {
        val messageIds = messages.map { it.id }
        if (messageIds.isEmpty()) {
            myReactionsByMessageId = emptyMap()
            adapter.setReactions(emptyMap())
            return
        }
        ensureBackgroundThread {
            val reactions = try {
                messageReactionsDB.getByMessageIds(messageIds)
            } catch (_: Exception) {
                emptyList()
            }
            val map = reactions
                .groupBy { it.messageId }
                .mapValues { entry ->
                    entry.value.map { it.emoji }.distinctBy { ReactionHelper.normalizeEmoji(it) }.joinToString(" ")
                }
            val mine = reactions
                .filter { it.sender == ReactionHelper.SENDER_ME }
                .associate { it.messageId to it.emoji }
            runOnUiThread {
                myReactionsByMessageId = mine
                adapter.setReactions(map)
            }
        }
    }

    private fun launchActivityForResult(
        intent: Intent,
        requestCode: Int,
        @StringRes error: Int = org.fossify.commons.R.string.no_app_found,
    ) {
        hideKeyboard()
        try {
            pendingActivityResultCode = requestCode
            activityResultLauncher.launch(intent)
        } catch (e: ActivityNotFoundException) {
            pendingActivityResultCode = null
            showErrorToast(getString(error))
        } catch (e: Exception) {
            pendingActivityResultCode = null
            showErrorToast(e)
        }
    }

    private fun getAttachmentsDir(): File {
        return File(cacheDir, "attachments").apply {
            if (!exists()) {
                mkdirs()
            }
        }
    }

    private fun handleCommittedContent(uri: Uri, mimeType: String?) {
        // IMEs can grant ephemeral URI permissions. Copy the content into our cache so sending works
        // reliably and doesn't trigger share-sheet / app chooser fallbacks.
        ensureBackgroundThread {
            try {
                val displayName = getFilenameFromUri(uri)
                val extFromName = displayName
                    .substringAfterLast('.', "")
                    .lowercase()
                    .takeIf { it.matches(Regex("[a-z0-9]{1,8}")) }

                // Prefer explicit, non-wildcard MIME types. Some IMEs report image/* for GIFs.
                val explicitMime = sequenceOf(mimeType, contentResolver.getType(uri))
                    .mapNotNull { it?.trim()?.takeIf { m -> !m.contains("*") && m.isNotBlank() } }
                    .firstOrNull()

                contentResolver.openInputStream(uri)?.use { input ->
                    val header = ByteArray(12)
                    val read = input.read(header)
                    val sig = if (read >= 6) String(header, 0, 6, Charsets.US_ASCII) else ""
                    val isGif = sig == "GIF87a" || sig == "GIF89a" || extFromName == "gif" || explicitMime == "image/gif"

                    val finalMime = when {
                        isGif -> "image/gif"
                        explicitMime != null -> explicitMime
                        extFromName != null -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(extFromName)
                        else -> null
                    }

                    val suffix = when {
                        isGif -> ".gif"
                        extFromName != null -> ".${extFromName}"
                        finalMime != null -> MimeTypeMap.getSingleton()
                            .getExtensionFromMimeType(finalMime)
                            ?.takeIf { it.isNotBlank() }
                            ?.let { ".${it}" }
                        else -> null
                    } ?: ".jpg"

                    val outFile = File.createTempFile("attachment_", suffix, getAttachmentsDir())
                    outFile.outputStream().use { output ->
                        if (read > 0) {
                            output.write(header, 0, read)
                        }
                        input.copyTo(output)
                    }

                    val cachedUri = getMyFileUri(outFile)
                    runOnUiThread {
                        addAttachment(cachedUri)
                    }
                } ?: return@ensureBackgroundThread
            } catch (_: Exception) {
            }
        }
    }

    private fun launchCapturePhotoIntent() {
        val imageFile = File.createTempFile("attachment_", ".jpg", getAttachmentsDir())
        capturedImageUri = getMyFileUri(imageFile)
        val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
            putExtra(MediaStore.EXTRA_OUTPUT, capturedImageUri)
        }
        launchActivityForResult(intent, CAPTURE_PHOTO_INTENT)
    }

    private fun launchCaptureVideoIntent() {
        val intent = Intent(MediaStore.ACTION_VIDEO_CAPTURE)
        launchActivityForResult(intent, CAPTURE_VIDEO_INTENT)
    }

    private fun launchCaptureAudioIntent() {
        val intent = Intent(MediaStore.Audio.Media.RECORD_SOUND_ACTION)
        launchActivityForResult(intent, CAPTURE_AUDIO_INTENT)
    }

    private fun launchGetContentIntent(mimeTypes: Array<String>, requestCode: Int) {
        Intent(Intent.ACTION_GET_CONTENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, mimeTypes)
            launchActivityForResult(this, requestCode)
        }
    }

    private fun launchPickContactIntent() {
        Intent(Intent.ACTION_PICK).apply {
            type = ContactsContract.Contacts.CONTENT_TYPE
            launchActivityForResult(this, PICK_CONTACT_INTENT)
        }
    }

    private fun addContactAttachment(contactUri: Uri) {
        ensureBackgroundThread {
            val contact = ContactsHelper(this).getContactFromUri(contactUri)
            if (contact != null) {
                val outputFile = File(getAttachmentsDir(), "${contact.contactId}.vcf")
                val outputStream = outputFile.outputStream()

                VcfExporter().exportContacts(
                    activity = this,
                    outputStream = outputStream,
                    contacts = arrayListOf(contact),
                    showExportingToast = false,
                ) {
                    if (it == ExportResult.EXPORT_OK) {
                        val vCardUri = getMyFileUri(outputFile)
                        runOnUiThread {
                            addAttachment(vCardUri)
                        }
                    } else {
                        toast(org.fossify.commons.R.string.unknown_error_occurred)
                    }
                }
            } else {
                toast(org.fossify.commons.R.string.unknown_error_occurred)
            }
        }
    }

    private fun getAttachmentsAdapter(): AttachmentsAdapter? {
        val adapter = binding.messageHolder.threadAttachmentsRecyclerview.adapter
        return adapter as? AttachmentsAdapter
    }

    private fun getAttachmentSelections() = getAttachmentsAdapter()?.attachments ?: emptyList()

    private fun addAttachment(uri: Uri) {
        val id = uri.toString()
        if (getAttachmentSelections().any { it.id == id }) {
            toast(R.string.duplicate_item_warning)
            return
        }

        var mimeType = contentResolver.getType(uri)
        if (mimeType == null) {
            toast(org.fossify.commons.R.string.unknown_error_occurred)
            return
        }

        // Some providers return wildcard-ish image types for GIFs. Use filename as a hint to keep
        // GIFs out of the image compression pipeline.
        val filenameHint = getFilenameFromUri(uri).lowercase()
        if (mimeType.lowercase().startsWith("image") && !mimeType.isGifMimeType() && filenameHint.endsWith(".gif")) {
            mimeType = "image/gif"
        }
        val isImage = mimeType.isImageMimeType()
        val isGif = mimeType.isGifMimeType()
        if (isGif || !isImage) {
            val meshAddress = if (!isMeshThread() && participants.size == 1 && !isSpecialNumber() && !isRecycleBin) {
                MeshDiscoveryManager.getMeshAddressForContact(this, participants.first())
            } else {
                null
            }
            // For mesh-capable recipients, allow larger attachments than MMS would permit.
            // Whether it will actually be sent via mesh depends on Mesh Mode at send time.
            val meshMode = MeshConfig.newInstance(this).getMeshMode()
            val bypassLimit = isMeshThread() || (!meshAddress.isNullOrBlank() && meshMode != MeshMode.STANDARD_ONLY)
            if (!bypassLimit) {
                // is it assumed that images will always be compressed below the max MMS size limit
                val fileSize = getFileSizeFromUri(uri)
                val mmsFileSizeLimit = config.mmsFileSizeLimit
                if (mmsFileSizeLimit != FILE_SIZE_NONE && fileSize > mmsFileSizeLimit) {
                    toast(R.string.attachment_sized_exceeds_max_limit, length = Toast.LENGTH_LONG)
                    return
                }
            }
        }

        // Some providers grant temporary URI permissions or serve content through ephemeral streams.
        // Cache GIFs locally so sending via mesh can reliably read the data and won't create empty
        // messages if the original URI becomes unreadable.
        val localAuthority = "${packageName}.provider"
        if (isGif && uri.authority != localAuthority) {
            ensureBackgroundThread {
                try {
                    val outFile = File.createTempFile("attachment_", ".gif", getAttachmentsDir())
                    contentResolver.openInputStream(uri)?.use { input ->
                        outFile.outputStream().use { output ->
                            input.copyTo(output)
                        }
                    } ?: run {
                        runOnUiThread { showErrorToast(getString(R.string.mesh_attachment_load_failed)) }
                        return@ensureBackgroundThread
                    }
                    val cachedUri = getMyFileUri(outFile)
                    runOnUiThread { addAttachment(cachedUri) }
                } catch (_: Exception) {
                    runOnUiThread { showErrorToast(getString(R.string.mesh_attachment_load_failed)) }
                }
            }
            return
        }

        var adapter = getAttachmentsAdapter()
        if (adapter == null) {
            adapter = AttachmentsAdapter(
                activity = this,
                recyclerView = binding.messageHolder.threadAttachmentsRecyclerview,
                onAttachmentsRemoved = {
                    binding.messageHolder.threadAttachmentsRecyclerview.beGone()
                    checkSendMessageAvailability()
                },
                onReady = { checkSendMessageAvailability() }
            )
            binding.messageHolder.threadAttachmentsRecyclerview.adapter = adapter
        }

        binding.messageHolder.threadAttachmentsRecyclerview.beVisible()
        val attachment = AttachmentSelection(
            id = id,
            uri = uri,
            mimetype = mimeType,
            filename = getFilenameFromUri(uri),
            isPending = isImage && !isGif
        )
        adapter.addAttachment(attachment)
        checkSendMessageAvailability()
    }

    private fun saveAttachments(resultData: Intent) {
        applicationContext.contentResolver.takePersistableUriPermission(
            resultData.data!!, FLAG_GRANT_READ_URI_PERMISSION or FLAG_GRANT_WRITE_URI_PERMISSION
        )
        val destinationUri = resultData.data ?: return
        ensureBackgroundThread {
            try {
                if (DocumentsContract.isTreeUri(destinationUri)) {
                    val outputDir = DocumentFile.fromTreeUri(this, destinationUri)
                        ?: return@ensureBackgroundThread
                    pendingAttachmentsToSave?.forEach { attachment ->
                        val documentFile = outputDir.createFile(
                            attachment.mimetype,
                            attachment.filename.takeIf { it.isNotBlank() }
                                ?: attachment.uriString.getFilenameFromPath()
                        ) ?: return@forEach
                        copyToUri(src = attachment.getUri(), dst = documentFile.uri)
                    }
                } else {
                    copyToUri(pendingAttachmentsToSave!!.first().getUri(), resultData.data!!)
                }

                toast(org.fossify.commons.R.string.file_saved)
            } catch (e: Exception) {
                showErrorToast(e)
            } finally {
                pendingAttachmentsToSave = null
            }
        }
    }

    private fun checkSendMessageAvailability() {
        binding.messageHolder.apply {
            if (threadTypeMessage.text!!.isNotEmpty() || (getAttachmentSelections().isNotEmpty() && !getAttachmentSelections().any { it.isPending })) {
                threadSendMessage.isEnabled = true
                threadSendMessage.isClickable = true
                threadSendMessage.alpha = 0.9f
            } else {
                threadSendMessage.isEnabled = false
                threadSendMessage.isClickable = false
                threadSendMessage.alpha = 0.4f
            }
        }

        updateMessageType()
    }

    private fun sendMessage() {
        var text = binding.messageHolder.threadTypeMessage.value
        if (text.isEmpty() && getAttachmentSelections().isEmpty()) {
            showErrorToast(getString(org.fossify.commons.R.string.unknown_error_occurred))
            return
        }
        scrollToBottom()

        text = removeDiacriticsIfNeeded(text)

        val meshMode = MeshConfig.newInstance(this).getMeshMode()
        val meshAddress = if (!isMeshThread() && participants.size == 1 && !isSpecialNumber() && !isRecycleBin) {
            MeshDiscoveryManager.getMeshAddressForContact(this, participants.first())
        } else {
            null
        }

        if (isMeshThread()) {
            if (isScheduledMessage) {
                showErrorToast(getString(R.string.mesh_scheduled_not_supported))
                return
            }
            val attachments = getAttachmentSelections()
            if (attachments.isNotEmpty()) {
                sendMeshMessageWithAttachments(
                    destination = participants.getAddresses().firstOrNull().orEmpty(),
                    text = text,
                    attachments = attachments,
                    allowFallback = false,
                    fallbackNumber = null
                )
            } else {
                sendMeshMessage(text)
            }
            return
        } else if (!meshAddress.isNullOrBlank() && meshMode != MeshMode.STANDARD_ONLY) {
            if (isScheduledMessage && meshMode == MeshMode.MESH_ONLY) {
                showErrorToast(getString(R.string.mesh_scheduled_not_supported))
                return
            }
            val attachments = getAttachmentSelections()
            val allowFallback = meshMode == MeshMode.MESH_WITH_FALLBACK
            val fallbackNumber = participants.getAddresses().firstOrNull { !LxmfAddress.isMeshLike(it) }
            if (attachments.isNotEmpty()) {
                // If attachments exceed MMS limits, fallback cannot deliver them. Still try mesh delivery,
                // but avoid a futile (and confusing) carrier fallback attempt.
                val allowFallbackForAttachments = allowFallback && areAttachmentsWithinMmsLimit(attachments)
                sendMeshMessageWithAttachments(
                    destination = meshAddress,
                    text = text,
                    attachments = attachments,
                    allowFallback = allowFallbackForAttachments,
                    fallbackNumber = fallbackNumber
                )
                return
            } else {
                val sent = sendMeshMessageToAddress(meshAddress, text, allowFallback, fallbackNumber)
                if (sent || meshMode == MeshMode.MESH_ONLY) {
                    return
                }
                if (fallbackNumber.isNullOrBlank()) {
                    showErrorToast(getString(R.string.mesh_delivery_failed))
                    return
                }
            }
        }

        val subscriptionId = availableSIMCards.getOrNull(currentSIMCardIndex)?.subscriptionId
            ?: SmsManager.getDefaultSmsSubscriptionId()

        if (isScheduledMessage) {
            sendScheduledMessage(text, subscriptionId)
        } else if (!confirmGroupMessageSendIfNeeded()) {
            sendNormalMessage(text, subscriptionId)
        }
    }

    private fun confirmGroupMessageSendIfNeeded(): Boolean {
        if (config.isGroupMessageMmsPreferenceResolved ||
            participants.getAddresses().distinct().size < 2
        ) {
            return false
        }
        if (isGroupMessageConfirmationVisible) {
            return true
        }

        isGroupMessageConfirmationVisible = true
        GroupMessageSendDialog(
            activity = this,
            callback = { sendAsGroupMms ->
                config.sendGroupMessageMMS = sendAsGroupMms
                sendMessage()
            },
            onDismiss = { isGroupMessageConfirmationVisible = false }
        )
        return true
    }

    private fun sendMeshMessage(text: String) {
        val addresses = participants.getAddresses()
        val destination = addresses.firstOrNull()
        if (destination.isNullOrBlank()) {
            showErrorToast(getString(org.fossify.commons.R.string.unknown_error_occurred))
            return
        }
        sendMeshMessageToAddress(destination, text, allowFallback = true)
    }

    private fun sendMeshMessageToAddress(
        destination: String,
        text: String,
        allowFallback: Boolean,
        fallbackNumber: String? = null
    ): Boolean {
        val normalized = LxmfAddress.normalize(destination)
        val destinationHash = LxmfAddress.decode(normalized)
        if (destinationHash == null) {
            showErrorToast(getString(R.string.mesh_invalid_address))
            return false
        }

        val meshMode = MeshConfig.newInstance(this).getMeshMode()
        if (meshMode == MeshMode.STANDARD_ONLY) {
            showErrorToast(getString(R.string.mesh_disabled))
            return false
        }

        val nowMs = System.currentTimeMillis()
        val timestamp = (nowMs / 1000L).toInt()
        val messageId = LxmfAddress.messageIdForHash(
            normalized.toByteArray(Charsets.UTF_8) + nowMs.toString().toByteArray()
        )
        val sent = LxmfRouter.sendText(destinationHash, text) {
            LxmfStore.markDelivered(this, messageId)
        }
        if (!sent) {
            if (allowFallback) {
                val fallbackAllowed = fallbackNumber != null && !LxmfAddress.isMeshLike(destination)
                if (fallbackAllowed) {
                    sendNormalMessage(text, SmsManager.getDefaultSmsSubscriptionId())
                    return true
                }
            }
            showErrorToast(getString(R.string.mesh_delivery_failed))
            return false
        }

        val meshThreadId = LxmfAddress.threadIdForAddress(normalized)
        if (threadId != meshThreadId) {
            threadId = meshThreadId
            conversation = LxmfStore.ensureConversation(this, normalized)
        }

        LxmfStore.storeOutgoing(this, normalized, text, timestamp, messageId)
        clearCurrentMessage()
        return true
    }

    private fun sendMeshMessageWithAttachments(
        destination: String,
        text: String,
        attachments: List<AttachmentSelection>,
        allowFallback: Boolean,
        fallbackNumber: String?
    ) {
        val normalized = LxmfAddress.normalize(destination)
        val destinationHash = LxmfAddress.decode(normalized)
        if (destinationHash == null) {
            showErrorToast(getString(R.string.mesh_invalid_address))
            return
        }
        val meshMode = MeshConfig.newInstance(this).getMeshMode()
        if (meshMode == MeshMode.STANDARD_ONLY) {
            showErrorToast(getString(R.string.mesh_disabled))
            return
        }

        val nowMs = System.currentTimeMillis()
        val timestamp = (nowMs / 1000L).toInt()
        val messageId = LxmfAddress.messageIdForHash(
            normalized.toByteArray(Charsets.UTF_8) + nowMs.toString().toByteArray()
        )

        ensureBackgroundThread {
            val payloads = buildMeshAttachmentPayloads(attachments)
            if (payloads.size != attachments.size) {
                runOnUiThread { showErrorToast(getString(R.string.mesh_attachment_load_failed)) }
                return@ensureBackgroundThread
            }
            val fields = LxmfAttachments.encode(payloads)
            val sent = LxmfRouter.sendText(destinationHash, text, fields) {
                LxmfStore.markDelivered(this, messageId)
            }
            if (!sent) {
                if (allowFallback && fallbackNumber != null) {
                    runOnUiThread {
                        sendNormalMessage(text, SmsManager.getDefaultSmsSubscriptionId())
                    }
                    return@ensureBackgroundThread
                }
                runOnUiThread {
                    showErrorToast(getString(R.string.mesh_delivery_failed))
                }
                return@ensureBackgroundThread
            }

            if (threadId != LxmfAddress.threadIdForAddress(normalized)) {
                threadId = LxmfAddress.threadIdForAddress(normalized)
                conversation = LxmfStore.ensureConversation(this, normalized)
            }

            LxmfStore.storeOutgoing(this, normalized, text, timestamp, messageId, payloads)
            runOnUiThread { clearCurrentMessage() }
        }
    }

    private fun areAttachmentsWithinMmsLimit(selections: List<AttachmentSelection>): Boolean {
        val limit = config.mmsFileSizeLimit
        if (limit == FILE_SIZE_NONE) return true
        selections.forEach { selection ->
            val mimeType = selection.mimetype
            val isImage = mimeType.isImageMimeType()
            val isGif = mimeType.isGifMimeType()
            if (!isGif && isImage) {
                // Images are compressed by our pipeline; don't block fallback on their current size.
                return@forEach
            }
            val fileSize = getFileSizeFromUri(selection.uri)
            if (fileSize != FILE_SIZE_NONE && fileSize > limit) {
                return false
            }
        }
        return true
    }

    private fun buildMeshAttachmentPayloads(selections: List<AttachmentSelection>): List<LxmfAttachmentPayload> {
        if (selections.isEmpty()) return emptyList()
        val result = ArrayList<LxmfAttachmentPayload>()
        selections.forEach { selection ->
            try {
                val data = contentResolver.openInputStream(selection.uri)?.use { it.readBytes() } ?: return@forEach
                result.add(LxmfAttachmentPayload(selection.filename, selection.mimetype, data))
            } catch (_: Exception) {
            }
        }
        return result
    }

    private fun sendScheduledMessage(text: String, subscriptionId: Int) {
        if (scheduledDateTime.millis < System.currentTimeMillis() + 1000L) {
            toast(R.string.must_pick_time_in_the_future)
            launchScheduleSendDialog(scheduledDateTime)
            return
        }

        if (confirmGroupMessageSendIfNeeded()) {
            return
        }

        refreshedSinceSent = false
        try {
            ensureBackgroundThread {
                val messageId = scheduledMessage?.id ?: generateRandomId()
                val message = buildScheduledMessage(text, subscriptionId, messageId)
                if (messages.isEmpty()) {
                    // create a temporary thread until a real message is sent
                    threadId = message.threadId
                    createTemporaryThread(message, message.threadId, conversation)
                }
                val conversation = conversationsDB.getConversationWithThreadId(threadId)
                if (conversation != null) {
                    val nowSeconds = (System.currentTimeMillis() / 1000).toInt()
                    conversationsDB.insertOrUpdate(
                        conversation.copy(
                            date = nowSeconds,
                            snippet = message.body
                        )
                    )
                }
                scheduleMessage(message)
                insertOrUpdateMessage(message)

                runOnUiThread {
                    clearCurrentMessage()
                    hideScheduleSendUi()
                    scheduledMessage = null
                }
            }
        } catch (e: Exception) {
            showErrorToast(
                e.localizedMessage ?: getString(org.fossify.commons.R.string.unknown_error_occurred)
            )
        }
    }

    private fun sendNormalMessage(text: String, subscriptionId: Int) {
        val addresses = participants.getAddresses().filterNot { LxmfAddress.isMeshLike(it) }
        if (addresses.isEmpty()) {
            showErrorToast(getString(R.string.mesh_disabled))
            return
        }
        val attachments = buildMessageAttachments()

        try {
            refreshedSinceSent = false
            sendMessageCompat(
                text, addresses, subscriptionId, attachments, messageToResend?.messageId, messageToResend?.isMMS == true
            )
            ensureBackgroundThread {
                val existingMessages = messages.toSortedMessages()
                val messages = getMessages(threadId, limit = maxOf(1, attachments.size))
                    .filterNotInByKey(existingMessages) { it.getStableId() }
                for (message in messages) {
                    insertOrUpdateMessage(message)
                }
            }
            clearCurrentMessage()
            if (text.trim().equals("stop", ignoreCase = true)) {
                markAsSpamAndBlock(addresses, finishThread = false)
            }

        } catch (e: Exception) {
            showErrorToast(e)
        } catch (e: Error) {
            showErrorToast(
                e.localizedMessage ?: getString(org.fossify.commons.R.string.unknown_error_occurred)
            )
        }
    }

    private fun clearCurrentMessage() {
        binding.messageHolder.threadTypeMessage.setText("")
        getAttachmentsAdapter()?.clear()
        checkSendMessageAvailability()
    }

    private fun insertOrUpdateMessage(message: Message) {
        val updatedMessages = messages.toSortedMessages().toMutableList()
        val messageIndex = updatedMessages.indexOfFirst { Message.areItemsTheSame(it, message) }
        if (messageIndex != -1) {
            updatedMessages[messageIndex] = message
        } else {
            updatedMessages.add(message)
        }
        messages = updatedMessages.toSortedMessages()

        val newItems = getThreadItems()
        runOnUiThread {
            threadItems = newItems
            getOrCreateThreadAdapter().apply {
                updateReactionMap(this)
            }.updateMessages(newItems, newItems.lastIndex)
            if (!refreshedSinceSent) {
                refreshMessages()
            }
        }
        messagesDB.insertOrUpdate(message)
        if (shouldUnarchive()) {
            updateConversationArchivedStatus(message.threadId, false)
            refreshConversations()
        }
    }

    // show selected contacts, properly split to new lines when appropriate
    // based on https://stackoverflow.com/a/13505029/1967672
    private fun showSelectedContact(views: ArrayList<View>) {
        binding.selectedContacts.removeAllViews()
        var newLinearLayout = LinearLayout(this)
        newLinearLayout.layoutParams =
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        newLinearLayout.orientation = LinearLayout.HORIZONTAL

        val sideMargin =
            (binding.selectedContacts.layoutParams as RelativeLayout.LayoutParams).leftMargin
        val mediumMargin = resources.getDimension(org.fossify.commons.R.dimen.medium_margin).toInt()
        val parentWidth = realScreenSize.x - sideMargin * 2
        val firstRowWidth =
            parentWidth - resources.getDimension(org.fossify.commons.R.dimen.normal_icon_size)
                .toInt() + sideMargin / 2
        var widthSoFar = 0
        var isFirstRow = true

        for (i in views.indices) {
            val layout = LinearLayout(this)
            layout.orientation = LinearLayout.HORIZONTAL
            layout.gravity = Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM
            layout.layoutParams =
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            views[i].measure(0, 0)

            var params =
                LinearLayout.LayoutParams(views[i].measuredWidth, LinearLayout.LayoutParams.WRAP_CONTENT)
            params.setMargins(0, 0, mediumMargin, 0)
            layout.addView(views[i], params)
            layout.measure(0, 0)
            widthSoFar += views[i].measuredWidth + mediumMargin

            val checkWidth = if (isFirstRow) firstRowWidth else parentWidth
            if (widthSoFar >= checkWidth) {
                isFirstRow = false
                binding.selectedContacts.addView(newLinearLayout)
                newLinearLayout = LinearLayout(this)
                newLinearLayout.layoutParams =
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                newLinearLayout.orientation = LinearLayout.HORIZONTAL
                params = LinearLayout.LayoutParams(layout.measuredWidth, layout.measuredHeight)
                params.topMargin = mediumMargin
                newLinearLayout.addView(layout, params)
                widthSoFar = layout.measuredWidth
            } else {
                if (!isFirstRow) {
                    (layout.layoutParams as LinearLayout.LayoutParams).topMargin = mediumMargin
                }
                newLinearLayout.addView(layout)
            }
        }
        binding.selectedContacts.addView(newLinearLayout)
    }

    private fun removeSelectedContact(id: Int) {
        participants =
            participants.filter { it.rawId != id }.toMutableList() as ArrayList<SimpleContact>
        showSelectedContacts()
        updateMessageType()
    }

    private fun getPhoneNumbersFromIntent(): ArrayList<String> {
        val numberFromIntent = intent.getStringExtra(THREAD_NUMBER)
        val numbers = ArrayList<String>()

        if (numberFromIntent != null) {
            if (numberFromIntent.startsWith('[') && numberFromIntent.endsWith(']')) {
                val type = object : TypeToken<List<String>>() {}.type
                numbers.addAll(Gson().fromJson(numberFromIntent, type))
            } else {
                numbers.add(numberFromIntent)
            }
        }
        return numbers
    }

    private fun fixParticipantNumbers(
        participants: ArrayList<SimpleContact>,
        properNumbers: ArrayList<String>,
    ): ArrayList<SimpleContact> {
        for (number in properNumbers) {
            for (participant in participants) {
                participant.phoneNumbers = participant.phoneNumbers.map {
                    val numberWithoutPlus = number.replace("+", "")
                    if (numberWithoutPlus == it.normalizedNumber.trim()) {
                        if (participant.name == it.normalizedNumber) {
                            participant.name = number
                        }
                        PhoneNumber(number, 0, "", number)
                    } else {
                        PhoneNumber(it.normalizedNumber, 0, "", it.normalizedNumber)
                    }
                } as ArrayList<PhoneNumber>
            }
        }

        return participants
    }

    fun saveMMS(attachments: List<Attachment>) {
        pendingAttachmentsToSave = attachments
        if (attachments.size == 1) {
            val attachment = attachments.first()
            Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                type = attachment.mimetype
                addCategory(Intent.CATEGORY_OPENABLE)
                putExtra(
                    Intent.EXTRA_TITLE,
                    attachment.filename.ifBlank { attachment.uriString.split("/").last() }
                )
                launchActivityForResult(
                    intent = this,
                    requestCode = PICK_SAVE_FILE_INTENT,
                    error = org.fossify.commons.R.string.system_service_disabled
                )
            }
        } else {
            Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
                addCategory(Intent.CATEGORY_DEFAULT)
                launchActivityForResult(
                    intent = this,
                    requestCode = PICK_SAVE_DIR_INTENT,
                    error = org.fossify.commons.R.string.system_service_disabled
                )
            }
        }
    }

    @Subscribe(threadMode = ThreadMode.ASYNC)
    fun refreshMessages(@Suppress("unused") event: Events.RefreshMessages) {
        if (isRecycleBin) {
            return
        }

        refreshedSinceSent = true
        allMessagesFetched = false

        if (isActivityVisible) {
            notificationManager.cancel(threadId.hashCode())
        }

        val messageSnapshot = messages.toSortedMessages()
        val lastMaxId = messageSnapshot.filterNot { it.isScheduled }.maxByOrNull { it.id }?.id ?: 0L
        val providerParticipantsChanged = reconcileProviderParticipants()
        val meshThread = isMeshThread()
        val newThreadId = if (meshThread) {
            threadId
        } else {
            getThreadId(participants.getAddresses().toSet())
        }
        val newMessages = getMessages(newThreadId, includeScheduledMessages = false)
        if (messageSnapshot.isNotEmpty() && messageSnapshot.all { it.isScheduled } && newMessages.isNotEmpty()) {
            // update scheduled messages with real thread id
            threadId = newThreadId
            updateScheduledMessagesThreadId(
                messages = messageSnapshot.filter { it.threadId != threadId },
                newThreadId = threadId
            )
        }

        messages = newMessages.apply {
            val scheduledMessages = messagesDB.getScheduledThreadMessages(threadId)
                .filterNot { it.isScheduled && it.millis() < System.currentTimeMillis() }
            addAll(scheduledMessages)
            if (config.useRecycleBin) {
                val recycledMessages = messagesDB.getThreadMessagesFromRecycleBin(threadId).toSet()
                removeAll(recycledMessages)
            }
        }.toSortedMessages()

        messages.filter { !it.isScheduled && !it.isReceivedMessage() && it.id > lastMaxId }
            .forEach { latestMessage ->
                messagesDB.insertOrIgnore(latestMessage)
            }

        setupAdapter()
        runOnUiThread {
            if (providerParticipantsChanged) {
                setupThreadTitle()
            }
            setupSIMSelector()
            askAboutChangedIdentity()
        }
    }

    private fun isMmsMessage(text: String): Boolean {
        if (isMeshThread()) {
            return false
        }
        val isGroupMms = participants.size > 1 && config.sendGroupMessageMMS
        val isLongMmsMessage = isLongMmsMessage(text)
        return getAttachmentSelections().isNotEmpty() || isGroupMms || isLongMmsMessage
    }

    private fun updateMessageType() {
        if (isMeshThread()) {
            binding.messageHolder.threadSendMessage.setText(R.string.mesh_message)
            return
        }
        val text = binding.messageHolder.threadTypeMessage.text.toString()
        val stringId = if (isMmsMessage(text)) {
            R.string.mms
        } else {
            R.string.sms
        }
        binding.messageHolder.threadSendMessage.setText(stringId)
    }

    private fun showScheduledMessageInfo(message: Message) {
        val items = arrayListOf(
            RadioItem(TYPE_EDIT, getString(R.string.update_message)),
            RadioItem(TYPE_SEND, getString(R.string.send_now)),
            RadioItem(TYPE_DELETE, getString(org.fossify.commons.R.string.delete))
        )
        RadioGroupDialog(
            activity = this,
            items = items,
            titleId = R.string.scheduled_message
        ) { any ->
            when (any as Int) {
                TYPE_DELETE -> cancelScheduledMessageAndRefresh(message.id)
                TYPE_EDIT -> editScheduledMessage(message)
                TYPE_SEND -> {
                    messages = messages.toSortedMessages()
                        .filterNot { Message.areItemsTheSame(message, it) }
                    extractAttachments(message)
                    sendNormalMessage(message.body, message.subscriptionId)
                    cancelScheduledMessageAndRefresh(message.id)
                }
            }
        }
    }

    private fun extractAttachments(message: Message) {
        val messageAttachment = message.attachment
        if (messageAttachment != null) {
            for (attachment in messageAttachment.attachments) {
                addAttachment(attachment.getUri())
            }
        }
    }

    private fun editScheduledMessage(message: Message) {
        scheduledMessage = message
        clearCurrentMessage()
        binding.messageHolder.threadTypeMessage.setText(message.body)
        extractAttachments(message)
        scheduledDateTime = DateTime(message.millis())
        showScheduleMessageDialog()
    }

    private fun cancelScheduledMessageAndRefresh(messageId: Long) {
        messages.firstOrNull { it.id == messageId && it.isScheduled }?.attachment?.attachments?.forEach {
            AudioPlayerManager.release(it.getUri())
        }
        ensureBackgroundThread {
            deleteScheduledMessage(messageId)
            cancelScheduleSendPendingIntent(messageId)
            refreshMessages()
        }
    }

    private fun launchScheduleSendDialog(originalDateTime: DateTime? = null) {
        askForExactAlarmPermissionIfNeeded {
            ScheduleMessageDialog(this, originalDateTime) { newDateTime ->
                if (newDateTime != null) {
                    scheduledDateTime = newDateTime
                    showScheduleMessageDialog()
                }
            }
        }
    }

    private fun setupScheduleSendUi() = binding.messageHolder.apply {
        val textColor = getProperTextColor()
        scheduledMessageHolder.background.applyColorFilter(getProperPrimaryColor().darkenColor())
        scheduledMessageIcon.applyColorFilter(textColor)
        scheduledMessageButton.apply {
            setTextColor(textColor)
            setOnClickListener {
                launchScheduleSendDialog(scheduledDateTime)
            }
        }

        discardScheduledMessage.apply {
            applyColorFilter(textColor)
            setOnClickListener {
                hideScheduleSendUi()
                if (scheduledMessage != null) {
                    cancelScheduledMessageAndRefresh(scheduledMessage!!.id)
                    scheduledMessage = null
                }
            }
        }
    }

    private fun showScheduleMessageDialog() {
        isScheduledMessage = true
        updateSendButtonDrawable()
        binding.messageHolder.scheduledMessageHolder.beVisible()

        val dateTime = scheduledDateTime
        val millis = dateTime.millis
        binding.messageHolder.scheduledMessageButton.text =
            if (dateTime.yearOfCentury().get() > DateTime.now().yearOfCentury().get()) {
                millis.formatDate(this)
            } else {
                val flags = FORMAT_SHOW_TIME or FORMAT_SHOW_DATE or FORMAT_NO_YEAR
                DateUtils.formatDateTime(this, millis, flags)
            }
    }

    private fun hideScheduleSendUi() {
        isScheduledMessage = false
        binding.messageHolder.scheduledMessageHolder.beGone()
        updateSendButtonDrawable()
    }

    private fun updateSendButtonDrawable() {
        val drawableResId = if (isScheduledMessage) {
            R.drawable.ic_schedule_send_vector
        } else {
            R.drawable.ic_send_vector
        }
        ResourcesCompat.getDrawable(resources, drawableResId, theme)?.apply {
            applyColorFilter(getProperTextColor())
            binding.messageHolder.threadSendMessage.setCompoundDrawablesWithIntrinsicBounds(
                null, this, null, null
            )
        }
    }

    private fun buildScheduledMessage(text: String, subscriptionId: Int, messageId: Long): Message {
        val threadId = if (messages.isEmpty()) messageId else threadId
        return Message(
            id = messageId,
            body = text,
            type = MESSAGE_TYPE_QUEUED,
            status = STATUS_NONE,
            participants = participants,
            date = (scheduledDateTime.millis / 1000).toInt(),
            read = false,
            threadId = threadId,
            isMMS = isMmsMessage(text),
            attachment = MessageAttachment(messageId, text, buildMessageAttachments(messageId)),
            senderPhoneNumber = "",
            senderName = "",
            senderPhotoUri = "",
            subscriptionId = subscriptionId,
            isScheduled = true
        )
    }

    private fun buildMessageAttachments(messageId: Long = -1L) = getAttachmentSelections()
        .map { Attachment(null, messageId, it.uri.toString(), it.mimetype, 0, 0, it.filename) }
        .toArrayList()

	    private fun setupAttachmentPickerView() = binding.messageHolder.attachmentPicker.apply {
	        val buttonColors = arrayOf(
	            org.fossify.commons.R.color.md_red_500,
	            org.fossify.commons.R.color.md_brown_500,
	            org.fossify.commons.R.color.md_pink_500,
	            org.fossify.commons.R.color.md_purple_500,
	            org.fossify.commons.R.color.md_teal_500,
	            org.fossify.commons.R.color.md_green_500,
	            org.fossify.commons.R.color.md_indigo_500,
	            org.fossify.commons.R.color.md_blue_500,
	            org.fossify.commons.R.color.md_amber_500
	        ).map { ResourcesCompat.getColor(resources, it, theme) }
	        arrayOf(
	            choosePhotoIcon,
	            chooseVideoIcon,
	            takePhotoIcon,
	            recordVideoIcon,
	            recordAudioIcon,
	            pickFileIcon,
	            pickContactIcon,
	            scheduleMessageIcon,
	            sendSatsIcon
	        ).forEachIndexed { index, icon ->
	            val iconColor = buttonColors[index]
	            icon.background.applyColorFilter(iconColor)
	            icon.applyColorFilter(iconColor.getContrastColor())
	        }

        val textColor = getProperTextColor()
	        arrayOf(
	            choosePhotoText,
	            chooseVideoText,
	            takePhotoText,
	            recordVideoText,
	            recordAudioText,
	            pickFileText,
	            pickContactText,
	            scheduleMessageText,
	            sendSatsText
	        ).forEach { it.setTextColor(textColor) }

        choosePhoto.setOnClickListener {
            launchGetContentIntent(arrayOf("image/*"), PICK_PHOTO_INTENT)
        }
        chooseVideo.setOnClickListener {
            launchGetContentIntent(arrayOf("video/*"), PICK_VIDEO_INTENT)
        }
        takePhoto.setOnClickListener {
            launchCapturePhotoIntent()
        }
        recordVideo.setOnClickListener {
            launchCaptureVideoIntent()
        }
        recordAudio.setOnClickListener {
            launchCaptureAudioIntent()
        }
        pickFile.setOnClickListener {
            launchGetContentIntent(arrayOf("*/*"), PICK_DOCUMENT_INTENT)
        }
        pickContact.setOnClickListener {
            launchPickContactIntent()
        }
	        scheduleMessage.setOnClickListener {
	            if (isScheduledMessage) {
	                launchScheduleSendDialog(scheduledDateTime)
	            } else {
	                launchScheduleSendDialog()
            }
        }

        sendSats.setOnClickListener {
            launchWalletSendToken()
        }
    }

    private fun launchWalletSendToken() {
        val secure = isMeshThread() ||
            (E2eManager.hasSharedSecret(this, threadId) && E2eManager.isThreadEncrypted(this, threadId))
        val intent = Intent().apply {
            setClassName(this@ThreadActivity, "org.fossify.phone.activities.WalletSendTokenActivity")
            putExtra(EXTRA_WALLET_SECURE_CHANNEL, secure)
        }
        launchActivityForResult(intent, WALLET_SEND_TOKEN_INTENT)
    }

    fun launchWalletRespondToPaymentRequest(requestText: String, action: String? = null) {
        val token = requestText.trim()
        if (token.isBlank()) return
        val secure = isMeshThread() ||
            (E2eManager.hasSharedSecret(this, threadId) && E2eManager.isThreadEncrypted(this, threadId))
        val intent = Intent().apply {
            setClassName(this@ThreadActivity, "org.fossify.phone.activities.WalletRespondRequestActivity")
            putExtra(EXTRA_WALLET_PAYMENT_REQUEST_TEXT, token)
            putExtra(EXTRA_WALLET_SECURE_CHANNEL, secure)
            action?.trim()?.takeIf { it.isNotBlank() }?.let {
                putExtra(EXTRA_WALLET_REQUEST_ACTION, it)
            }
        }
        launchActivityForResult(intent, WALLET_RESPOND_REQUEST_INTENT)
    }

    private fun showAttachmentPicker() {
        binding.messageHolder.attachmentPickerDivider.showWithAnimation()
        binding.messageHolder.attachmentPickerHolder.showWithAnimation()
        animateAttachmentButton(rotation = -135f)
    }

    private fun maybeSetupRecycleBinView() {
        if (isRecycleBin) {
            binding.messageHolder.root.beGone()
        }
    }

    private fun hideAttachmentPicker() {
        binding.messageHolder.attachmentPickerDivider.beGone()
        binding.messageHolder.attachmentPickerHolder.apply {
            beGone()
            updateLayoutParams<ConstraintLayout.LayoutParams> {
                height = config.keyboardHeight
            }
        }
        animateAttachmentButton(rotation = 0f)
    }

    private fun animateAttachmentButton(rotation: Float) {
        binding.messageHolder.threadAddAttachment.animate()
            .rotation(rotation)
            .setDuration(500L)
            .setInterpolator(OvershootInterpolator())
            .start()
    }

    private fun getBottomBarColor() = if (isDynamicTheme()) {
        ContextCompat.getColor(this, org.fossify.commons.R.color.you_bottom_bar_color)
    } else {
        getBottomNavigationBackgroundColor()
    }

    fun setupMessagingEdgeToEdge() {
        ViewCompat.setOnApplyWindowInsetsListener(
            binding.messageHolder.threadTypeMessage
        ) { view, insets ->
            val type = WindowInsetsCompat.Type.ime()
            val isKeyboardVisible = insets.isVisible(type)
            if (isKeyboardVisible) {
                val keyboardHeight = insets.getInsets(type).bottom
                val bottomBarHeight = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom

                // check keyboard height just to be sure, 150 seems like a good middle ground between ime and navigation bar
                config.keyboardHeight = if (keyboardHeight > 150) {
                    keyboardHeight - bottomBarHeight
                } else {
                    getDefaultKeyboardHeight()
                }
                hideAttachmentPicker()
            } else if (isAttachmentPickerVisible) {
                showAttachmentPicker()
            }

            insets
        }
    }

    companion object {
        private const val TYPE_EDIT = 14
        private const val TYPE_SEND = 15
        private const val TYPE_DELETE = 16
        private const val MIN_DATE_TIME_DIFF_SECS = 300
        private const val SCROLL_TO_BOTTOM_FAB_LIMIT = 20
        private const val PREFETCH_THRESHOLD = 45
        private const val THREAD_SYNC_COOLDOWN_MS = 30_000L
        private const val THREAD_INITIAL_LOAD_LIMIT = 200
        private const val PREFS_NAME = "Prefs"
        private const val WALLET_SELECTED_FEDERATION_ID = "wallet_selected_federation_id"
        private const val WALLET_LAST_ONCHAIN_ADDRESS = "wallet_last_onchain_address"
        private const val WALLET_LAST_LIGHTNING_ADDRESS = "wallet_last_lightning_address"
        private val threadSyncTimes = ConcurrentHashMap<Long, Long>()
    }
}
