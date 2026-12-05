package com.rally.tracker.ui.welcome

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rally.tracker.auth.GoogleAuthClient
import com.rally.tracker.auth.SignInResult
import com.rally.tracker.data.prefs.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SignInUiState(val busy: Boolean = false, val error: String? = null)

/** Shared by the welcome screen and the "Sign in" row in Settings. */
@HiltViewModel
class SignInViewModel @Inject constructor(
    private val auth: GoogleAuthClient,
    private val settings: SettingsRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(SignInUiState())
    val state: StateFlow<SignInUiState> = _state.asStateFlow()

    fun signIn(activityContext: Context) {
        if (_state.value.busy) return
        _state.value = SignInUiState(busy = true)
        viewModelScope.launch {
            when (val result = auth.signIn(activityContext)) {
                is SignInResult.Success -> {
                    settings.saveProfile(result.profile)
                    _state.value = SignInUiState()
                }
                SignInResult.Cancelled -> _state.value = SignInUiState()
                is SignInResult.Failed -> _state.value = SignInUiState(error = result.message)
            }
        }
    }

    fun continueWithoutSignIn() {
        viewModelScope.launch { settings.setWelcomeDone() }
    }

    fun dismissError() = _state.update { it.copy(error = null) }
}
