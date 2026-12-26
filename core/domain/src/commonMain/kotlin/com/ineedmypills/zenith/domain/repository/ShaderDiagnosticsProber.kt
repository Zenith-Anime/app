package com.ineedmypills.zenith.domain.repository

import com.ineedmypills.zenith.domain.model.DiagnosticItemResult

public interface ShaderDiagnosticsProber {
    public suspend fun probeShaders(): List<DiagnosticItemResult>
}
