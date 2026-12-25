package hyro.music.bish4l.listentogether

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat

class ListenTogetherActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val manager = ListenTogetherManager.getInstance() ?: return
        val notifId = intent.getIntExtra(ListenTogetherManager.EXTRA_NOTIFICATION_ID, 0)

        NotificationManagerCompat.from(context).cancel(notifId)

        when (intent.action) {
            ListenTogetherManager.ACTION_APPROVE_JOIN -> {
                val requestId = intent.getStringExtra(ListenTogetherManager.EXTRA_REQUEST_ID) ?: return
                manager.approveJoin(requestId)
            }
            ListenTogetherManager.ACTION_REJECT_JOIN -> {
                val requestId = intent.getStringExtra(ListenTogetherManager.EXTRA_REQUEST_ID) ?: return
                manager.rejectJoin(requestId)
            }
            ListenTogetherManager.ACTION_APPROVE_SUGGESTION -> {
                val suggestionId = intent.getStringExtra(ListenTogetherManager.EXTRA_SUGGESTION_ID) ?: return
                manager.approveSuggestion(suggestionId)
            }
            ListenTogetherManager.ACTION_REJECT_SUGGESTION -> {
                val suggestionId = intent.getStringExtra(ListenTogetherManager.EXTRA_SUGGESTION_ID) ?: return
                manager.rejectSuggestion(suggestionId)
            }
        }
    }
}
