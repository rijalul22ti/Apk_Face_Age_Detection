package com.example.agedetection

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.support.common.ops.NormalizeOp
import org.tensorflow.lite.support.image.ImageProcessor
import org.tensorflow.lite.support.image.TensorImage
import org.tensorflow.lite.support.image.ops.ResizeOp
import org.tensorflow.lite.support.tensorbuffer.TensorBuffer
import java.io.FileInputStream
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

class ResultActivity : AppCompatActivity() {

    private val ageLabels = arrayOf("age 01-10", "age 11-20", "age 21-30", "age 31-40", "age 41-55", "age 56+")
    private var tfliteInterpreter: Interpreter? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_result)

        val ivPreviewResult = findViewById<ImageView>(R.id.ivPreviewResult)
        val tvResultAge = findViewById<TextView>(R.id.tvResultAge)

        try {
            tfliteInterpreter = Interpreter(loadModelFile())
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(this, "Gagal memuat model TFLite: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
        }

        // Baca dari file path, bukan byte array langsung
        val imagePath = intent.getStringExtra("EXTRA_IMAGE_PATH")
        val bitmap = imagePath?.let { BitmapFactory.decodeFile(it) }

        if (bitmap != null) {
            ivPreviewResult.setImageBitmap(bitmap)

            tfliteInterpreter?.let { interpreter ->
                try {
                    val imageProcessor = ImageProcessor.Builder()
                        .add(ResizeOp(224, 224, ResizeOp.ResizeMethod.BILINEAR))
                        // .add(NormalizeOp(0.0f, 255.0f))
                        .build()

                    val tensorImage = TensorImage(org.tensorflow.lite.DataType.FLOAT32)
                    tensorImage.load(bitmap)
                    val processedImage = imageProcessor.process(tensorImage)

                    val outputBuffer = TensorBuffer.createFixedSize(intArrayOf(1, 6), org.tensorflow.lite.DataType.FLOAT32)

                    interpreter.run(processedImage.buffer, outputBuffer.buffer.rewind())

                    val outputArray = outputBuffer.floatArray

                    var maxIndex = 0
                    var maxScore = outputArray[0]
                    for (i in outputArray.indices) {
                        if (outputArray[i] > maxScore) {
                            maxScore = outputArray[i]
                            maxIndex = i
                        }
                    }

                    val confidence = maxScore * 100
                    tvResultAge.text = String.format("Prediksi Umur: %s (%.2f%%)", ageLabels[maxIndex], confidence)

                } catch (e: Exception) {
                    e.printStackTrace()
                    tvResultAge.text = "Error proses: ${e.localizedMessage}"
                }
            } ?: run {
                tvResultAge.text = "Model tidak terinisialisasi"
            }
        } else {
            tvResultAge.text = "Gambar tidak ditemukan"
        }
    }

    private fun loadModelFile(): MappedByteBuffer {
        val fileDescriptor = assets.openFd("mobilenetv3large.tflite")
        val inputStream = FileInputStream(fileDescriptor.fileDescriptor)
        val fileChannel = inputStream.channel
        val startOffset = fileDescriptor.startOffset
        val declaredLength = fileDescriptor.declaredLength
        return fileChannel.map(FileChannel.MapMode.READ_ONLY, startOffset, declaredLength)
    }

    override fun onDestroy() {
        tfliteInterpreter?.close()
        super.onDestroy()
    }
}