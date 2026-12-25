package hyro.music.bish4l.viewmodels

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import hyro.music.bish4l.listentogether.ListenTogetherManager
import javax.inject.Inject

@HiltViewModel
class ListenTogetherViewModel @Inject constructor(
    private val manager: ListenTogetherManager,
) : ViewModel() {

    val connectionState = manager.connectionState
    val roomState = manager.roomState
    val role = manager.role
    val logs = manager.logs
    val events = manager.events
    val blockedUsernames = manager.blockedUsernames
    val activeServerUrl = manager.activeServerUrl

    init {
        manager.initialize()
    }

    fun resolveDefaultDisplayName(): String = manager.resolveDefaultDisplayName()

    fun createRoom(username: String) {
        manager.createRoom(username)
    }

    fun joinRoom(roomCode: String, username: String) {
        manager.joinRoom(roomCode, username)
    }

    fun leaveRoom() {
        manager.leaveRoom()
    }

    fun approveJoin(requestId: String) {
        manager.approveJoin(requestId)
    }

    fun rejectJoin(requestId: String) {
        manager.rejectJoin(requestId)
    }

    fun approveSuggestion(suggestionId: String, playNext: Boolean = false) {
        manager.approveSuggestion(suggestionId, playNext)
    }

    fun rejectSuggestion(suggestionId: String) {
        manager.rejectSuggestion(suggestionId)
    }

    fun kickUser(memberId: String) {
        manager.kickUser(memberId)
    }

    fun blockUser(username: String) {
        manager.blockUser(username)
    }

    fun unblockUser(username: String) {
        manager.unblockUser(username)
    }

    fun clearLogs() {
        manager.clearLogs()
    }

    fun setHostOnlyControl(enabled: Boolean) {
        manager.setHostOnlyControl(enabled)
    }

    fun setJoinApproval(enabled: Boolean) {
        manager.setJoinApproval(enabled)
    }
}
