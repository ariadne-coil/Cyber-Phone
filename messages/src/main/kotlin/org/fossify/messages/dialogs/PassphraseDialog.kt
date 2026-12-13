package org.fossify.messages.dialogs

import android.app.Activity
import android.content.DialogInterface.BUTTON_POSITIVE
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.getAlertDialogBuilder
import org.fossify.commons.extensions.setupDialogStuff
import org.fossify.commons.extensions.showKeyboard
import org.fossify.commons.extensions.toast
import org.fossify.messages.R
import org.fossify.messages.databinding.DialogPassphraseBinding
import org.fossify.messages.helpers.E2eKeyBackup

/** @param isNew whether the user chooses the passphrase now, so it has to be repeated and long enough */
class PassphraseDialog(
    private val activity: Activity,
    private val isNew: Boolean,
    private val callback: (passphrase: CharArray) -> Unit,
) {
    init {
        val binding = DialogPassphraseBinding.inflate(activity.layoutInflater).apply {
            passphraseNote.beVisibleIf(isNew)
            passphraseRepeatInputLayout.beVisibleIf(isNew)
        }
        val title = if (isNew) R.string.e2e_backup_passphrase_new else R.string.e2e_backup_passphrase_enter

        activity.getAlertDialogBuilder()
            .setPositiveButton(org.fossify.commons.R.string.ok, null)
            .setNegativeButton(org.fossify.commons.R.string.cancel, null)
            .apply {
                activity.setupDialogStuff(binding.root, this, title) { alertDialog ->
                    alertDialog.showKeyboard(binding.passphraseText)
                    alertDialog.getButton(BUTTON_POSITIVE).setOnClickListener {
                        val passphrase = binding.passphraseText.text?.toString().orEmpty()
                        val repeated = binding.passphraseRepeatText.text?.toString().orEmpty()
                        when {
                            isNew && passphrase.length < E2eKeyBackup.MIN_PASSPHRASE_LENGTH -> activity.toast(
                                activity.getString(
                                    R.string.e2e_backup_passphrase_too_short,
                                    E2eKeyBackup.MIN_PASSPHRASE_LENGTH
                                )
                            )

                            isNew && passphrase != repeated -> activity.toast(R.string.e2e_backup_passphrase_mismatch)
                            passphrase.isNotEmpty() -> {
                                alertDialog.dismiss()
                                callback(passphrase.toCharArray())
                            }
                        }
                    }
                }
            }
    }
}
