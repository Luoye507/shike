package com.ddlradar.app.ui.common

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal abstract class FormViewModel : ViewModel() {
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        protected set
    var saved by mutableStateOf<String?>(null)
        protected set

    protected fun submit(action: suspend () -> Unit) {
        if (busy || saved != null) return
        busy = true
        error = null
        viewModelScope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = "操作失败 · ${failure.localizedMessage}"
            } finally {
                busy = false
            }
        }
    }
}
