package com.blshu.kotori.ui.home

import com.blshu.kotori.model.KotoriStatus

data class HomeUiState(
    val status: KotoriStatus = KotoriStatus.Inactive,
    val logs: List<String> = listOf("Kotori ready. Waiting for activation...")
)
