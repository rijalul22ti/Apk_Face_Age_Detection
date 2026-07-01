package com.example.agedetection

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facedetector.FaceDetector
import com.google.mediapipe.tasks.vision.facedetector.FaceDetectorResult
import java.io.ByteArrayOutputStream
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var viewFinder: PreviewView
    private lateinit var cameraExecutor: ExecutorService
    private var imageCapture: ImageCapture? = null
    private var faceDetector: FaceDetector? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private var faceDetectedSince: Long = 0L
    private var isCapturing = false
    private val AUTO_CAPTURE_DELAY_MS = 1000L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)

        viewFinder = findViewById(R.id.viewFinder)
        cameraExecutor = Executors.newSingleThreadExecutor()

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        findViewById<ImageView>(R.id.btnBack)?.setOnClickListener {
            finish()
        }

        setupFaceDetector()

        if (allPermissionsGranted()) {
            startCamera()
        } else {
            requestPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun setupFaceDetector() {
        val baseOptions = BaseOptions.builder()
            .setModelAssetPath("face_detector.tflite")
            .build()

        val options = FaceDetector.FaceDetectorOptions.builder()
            .setBaseOptions(baseOptions)
            .setRunningMode(RunningMode.LIVE_STREAM)
            .setMinDetectionConfidence(0.5f)
            .setResultListener(::onFaceDetectorResult)
            .setErrorListener { e -> Log.e("FaceDetector", "Error: ${e.message}") }
            .build()

        faceDetector = FaceDetector.createFromOptions(this, options)
    }

    private fun onFaceDetectorResult(result: FaceDetectorResult, input: com.google.mediapipe.framework.image.MPImage) {
        val faceFound = result.detections().isNotEmpty()

        runOnUiThread {
            if (faceFound && !isCapturing) {
                if (faceDetectedSince == 0L) {
                    faceDetectedSince = System.currentTimeMillis()
                } else if (System.currentTimeMillis() - faceDetectedSince >= AUTO_CAPTURE_DELAY_MS) {
                    isCapturing = true
                    takePhotoManual()
                }
            } else if (!faceFound) {
                faceDetectedSince = 0L
            }
        }
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)

        cameraProviderFuture.addListener({
            val cameraProvider: ProcessCameraProvider = cameraProviderFuture.get()

            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(viewFinder.surfaceProvider)
            }

            imageCapture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .build()

            val imageAnalyzer = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also {
                    it.setAnalyzer(cameraExecutor) { imageProxy ->
                        detectFace(imageProxy)
                    }
                }

            val cameraSelector = CameraSelector.DEFAULT_FRONT_CAMERA

            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    this, cameraSelector, preview, imageCapture, imageAnalyzer
                )
            } catch (xc: Exception) {
                Log.e("CameraX", "Gagal memuat kamera", xc)
            }

        }, ContextCompat.getMainExecutor(this))
    }

    private fun detectFace(imageProxy: ImageProxy) {
        if (isCapturing) {
            imageProxy.close()
            return
        }
        try {
            val bitmap = imageProxy.toBitmap()
            val rotatedBitmap = rotateBitmap(bitmap, imageProxy.imageInfo.rotationDegrees.toFloat())
            val mpImage = BitmapImageBuilder(rotatedBitmap).build()
            faceDetector?.detectAsync(mpImage, imageProxy.imageInfo.timestamp)
        } catch (e: Exception) {
            Log.e("FaceDetector", "Error deteksi wajah", e)
        } finally {
            imageProxy.close()
        }
    }

    private fun rotateBitmap(source: Bitmap, degrees: Float): Bitmap {
        if (degrees == 0f) return source
        val matrix = android.graphics.Matrix()
        matrix.postRotate(degrees)
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    private fun takePhotoManual() {
        val imageCapture = imageCapture ?: return

        imageCapture.takePicture(
            cameraExecutor,
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    try {
                        val rotationDegrees = image.imageInfo.rotationDegrees
                        val rawBitmap = image.toBitmap()

                        val correctedBitmap = rotateAndMirrorBitmap(rawBitmap, rotationDegrees)

                        // Simpan ke file cache, bukan kirim byte array langsung
                        val file = java.io.File(cacheDir, "captured_face.jpg")
                        java.io.FileOutputStream(file).use { out ->
                            correctedBitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
                        }

                        runOnUiThread {
                            val intent = Intent(this@MainActivity, ResultActivity::class.java).apply {
                                putExtra("EXTRA_IMAGE_PATH", file.absolutePath)
                            }
                            startActivity(intent)
                            finish()
                        }
                    } catch (e: Exception) {
                        Log.e("CameraX", "Error pemrosesan foto", e)
                        showToastOnMainThread("Terjadi kesalahan saat memproses foto")
                        isCapturing = false
                        faceDetectedSince = 0L
                    } finally {
                        image.close()
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    Log.e("CameraX", "Gagal mengambil foto: ${exception.message}", exception)
                    showToastOnMainThread("Gagal mengambil foto otomatis")
                    isCapturing = false
                    faceDetectedSince = 0L
                }
            }
        )
    }

    private fun rotateAndMirrorBitmap(source: Bitmap, rotationDegrees: Int): Bitmap {
        val matrix = android.graphics.Matrix()
        matrix.postRotate(rotationDegrees.toFloat())
        matrix.postScale(-1f, 1f, source.width / 2f, source.height / 2f)
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    private fun showToastOnMainThread(message: String) {
        runOnUiThread {
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        }
    }

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) startCamera() else Toast.makeText(
            this,
            "Izin kamera ditolak",
            Toast.LENGTH_LONG
        ).show()
    }

    private fun allPermissionsGranted() = ContextCompat.checkSelfPermission(
        baseContext, Manifest.permission.CAMERA
    ) == PackageManager.PERMISSION_GRANTED

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
        faceDetector?.close()
    }
}