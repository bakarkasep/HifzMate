package lat.palm.hifzmate.ui.common

import android.content.Context
import android.view.LayoutInflater
import androidx.appcompat.app.AlertDialog
import lat.palm.hifzmate.databinding.DialogPermissionBinding

object PermissionDialogHelper {
    fun showNotificationPermissionDialog(
        context: Context,
        onAllow: () -> Unit,
        onLater: () -> Unit = {}
    ): AlertDialog {
        val binding = DialogPermissionBinding.inflate(LayoutInflater.from(context))
        val dialog = AlertDialog.Builder(context)
            .setView(binding.root)
            .setCancelable(true)
            .create()

        binding.btnAllowNotifications.setOnClickListener {
            dialog.dismiss()
            onAllow()
        }
        binding.btnLater.setOnClickListener {
            dialog.dismiss()
            onLater()
        }

        dialog.show()
        return dialog
    }
}
