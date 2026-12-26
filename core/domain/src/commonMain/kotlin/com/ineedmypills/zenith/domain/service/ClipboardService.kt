package com.ineedmypills.zenith.domain.service

public interface ClipboardService {
    public fun copyText(
        text: String,
        label: String = "Zenith"
    )
}
