package com.woicerec.app.ml

import android.content.res.AssetManager
import com.k2fsa.sherpa.onnx.OfflineSpeechDenoiserDpdfNetModelConfig
import com.k2fsa.sherpa.onnx.OfflineSpeechDenoiserGtcrnModelConfig
import com.k2fsa.sherpa.onnx.OfflineSpeechDenoiserModelConfig
import com.k2fsa.sherpa.onnx.OnlineSpeechDenoiser
import com.k2fsa.sherpa.onnx.OnlineSpeechDenoiserConfig
import com.woicerec.app.data.NoiseModel

/** GTCRN o DPDFNet2 sobre sherpa-onnx. Los dos modelos van en assets y trabajan a 16 kHz. */
class SherpaNoiseSuppressor(assets: AssetManager, model: NoiseModel) : NoiseSuppressor {

    private val denoiser = OnlineSpeechDenoiser(
        assets,
        OnlineSpeechDenoiserConfig(
            when (model) {
                NoiseModel.FAST -> OfflineSpeechDenoiserModelConfig(
                    gtcrn = OfflineSpeechDenoiserGtcrnModelConfig("gtcrn_simple.onnx"),
                )
                NoiseModel.QUALITY -> OfflineSpeechDenoiserModelConfig(
                    dpdfnet = OfflineSpeechDenoiserDpdfNetModelConfig("dpdfnet2.onnx"),
                )
            },
        ),
    )

    // Medidos en PC comparando la salida con la entrada.
    override val delay = when (model) {
        NoiseModel.FAST -> 0
        NoiseModel.QUALITY -> 640
    }

    override fun process(pcm: FloatArray): FloatArray = denoiser.run(pcm, SAMPLE_RATE).samples
    override fun reset() = denoiser.reset()
    override fun release() = denoiser.release()
}
