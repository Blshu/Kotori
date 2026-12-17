#!/usr/bin/env kotlin

package com.blshu.kotori.model

sealed interface KotoriStatus {
    data object Inactive : KotoriStatus
    data class Running(val step: String) : KotoriStatus
    data class Active(val uid: Int = 2000) : KotoriStatus
    data class Error(val message: String) : KotoriStatus
}
