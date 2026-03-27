package com.example.accuratetranscriber

import java.util.UUID

data class TranscriptionResult(
    val text: String,
    val id: UUID = UUID.randomUUID()
)
