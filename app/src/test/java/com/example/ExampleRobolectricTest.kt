package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.data.ApiKeyManager
import com.example.data.CarAnalyzerRepository
import com.example.data.InvalidCarImageException
import com.example.data.VisionProvider
import com.example.model.CarDataRepository
import com.example.util.ImageUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Car 360", appName)
    }

    @Test
    fun testImageUtilsColorExtraction() {
        val bitmap = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.rgb(0, 119, 200))

        val color = ImageUtils.extractDominantVehicleColor(bitmap)
        assertNotNull(color)
        assertTrue(color.isNotBlank())
    }

    @Test
    fun testImageUtilsColorDetailsExtraction() {
        val bitmap = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.rgb(0, 119, 200))

        val info = ImageUtils.extractVehicleColorDetails(bitmap)
        assertNotNull(info)
        assertTrue(info.colorName.isNotBlank())
        assertTrue(info.hexCode.startsWith("#"))
        assertTrue(info.finishType.isNotBlank())
        assertTrue(info.toneDescription.isNotBlank())
    }

    @Test
    fun testMaruti800SpecificationIntegrity() {
        val profile = CarDataRepository.findProfileByName("Maruti Suzuki 800")
        assertNotNull("Maruti 800 profile should exist in catalog", profile)
        assertEquals("Maruti Suzuki 800", profile?.makeAndModel)
        assertEquals("Maruti Suzuki", profile?.brandMake)
        assertTrue(profile?.enginePowertrain?.contains("796 cc") == true)
        assertTrue(profile?.horsepower?.contains("37 bhp") == true)
        assertTrue(profile?.topSpeedMileage?.contains("144 km/h") == true)
    }

    @Test
    fun testDefaultIdentificationPrioritizesMaruti800() {
        val result = CarDataRepository.createEstimatedIdentification(
            detectedColor = "Superior White",
            aspectRatio = 1.33f,
            uniqueSeed = 12345
        )
        assertNotNull(result)
        assertEquals("Maruti Suzuki 800", result.makeAndModel)
        assertEquals("Superior White", result.colorDetails.primaryColorName)
        assertTrue(result.enginePowertrain.contains("796 cc"))
        assertTrue(result.toSystematicReport().contains("CAR 360 SYSTEMATIC AUTOMOTIVE SPEC SHEET"))
        assertTrue(result.toSystematicReport().contains("Maruti Suzuki 800"))
    }

    @Test
    fun testCreateCameraTempUriAndPersistentGarageStorage() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val uri = ImageUtils.createCameraTempUri(context)
        assertNotNull(uri)
        assertTrue(uri.toString().startsWith("content://"))

        val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val savedUri = ImageUtils.savePersistentGarageImage(context, bitmap)
        assertNotNull(savedUri)
        assertTrue(savedUri!!.startsWith("file://"))
        ImageUtils.deletePersistentImageIfOwned(context, savedUri)
    }

    @Test
    fun testApiKeyManagerSanitizationEncryptionAndProviders() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = ApiKeyManager(context)

        manager.setCustomApiKey("  \"AIzaSyNewValidApiKeyTest123\"\n ")
        assertEquals("AIzaSyNewValidApiKeyTest123", manager.getCustomApiKey())
        assertEquals("AIzaSyNewValidApiKeyTest123", manager.getEffectiveApiKey())
        assertEquals(VisionProvider.GEMINI, manager.detectProvider())
        assertTrue(manager.hasValidApiKey())

        manager.setCustomApiKey("sk-proj-user-custom-vision-key-12345")
        assertEquals(VisionProvider.OPENAI, manager.detectProvider())

        manager.setCustomApiKey("gsk_user_groq_key_12345")
        assertEquals(VisionProvider.GROQ, manager.detectProvider())

        manager.setCustomApiKey("sk-or-v1-openrouter-key")
        assertEquals(VisionProvider.OPENROUTER, manager.detectProvider())

        manager.setCustomApiKey("sk-ant-anthropic-key")
        assertEquals(VisionProvider.ANTHROPIC, manager.detectProvider())

        manager.clearCustomApiKey()
        assertEquals("", manager.getCustomApiKey())
    }

    @Test
    fun testModelCacheRoundtripAndInvalidation() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = ApiKeyManager(context)
        val models = listOf("gemini-2.5-flash", "gemini-2.5-pro")
        manager.saveCachedModels("gemini", models)
        assertEquals(models, manager.getCachedModels("gemini"))

        manager.invalidateCachedModels("gemini")
        assertTrue(manager.getCachedModels("gemini").isEmpty())
    }

    @Test
    fun testParseCarResponseJsonAndMarkdownAndNonCar() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = CarAnalyzerRepository(context)
        val colorInfo = ImageUtils.ExtractedColorInfo(
            colorName = "Pearl White",
            hexCode = "#F8FAFC",
            finishType = "Multi-Coat Pearl",
            estimatedCode = "PPSW",
            toneDescription = "Lustrous white"
        )

        val jsonPayload = """
            {
              "is_car": true,
              "make_and_model": "Tesla Model 3 Performance",
              "brand": "Tesla",
              "model": "Model 3 Performance",
              "year_gen": "2024–Present (Highland)",
              "segment": "Electric Sports Sedan",
              "exterior_color": "Pearl White Multi-Coat",
              "engine": "Dual-Motor Electric",
              "drivetrain": "AWD",
              "horsepower": "510 hp",
              "torque": "741 Nm",
              "transmission": "Single-Speed",
              "fuel_type": "Electric (BEV)",
              "confidence": "High"
            }
        """.trimIndent()
        val parsedJson = repo.parseCarResponse(jsonPayload, colorInfo)
        assertEquals("Tesla Model 3 Performance", parsedJson.makeAndModel)
        assertEquals("Tesla", parsedJson.brandMake)
        assertEquals("510 hp", parsedJson.horsepower)
        assertFalse(parsedJson.isFallback)

        val mdPayload = """
            **Make & Model:** Hyundai Creta SX
            **Estimated Year/Gen:** 2024 Facelift
            **Body Style:** 5-Door Compact SUV
            - **Engine/Powertrain:** 1.5L Turbo GDi
            - **Horsepower:** 158 bhp
        """.trimIndent()
        val parsedMd = repo.parseCarResponse(mdPayload, colorInfo)
        assertEquals("Hyundai Creta SX", parsedMd.makeAndModel)
        assertEquals("1.5L Turbo GDi", parsedMd.enginePowertrain)

        assertTrue(repo.isNotCarResponse("""{"is_car": false, "not_car_reason": "A laptop"}"""))
        assertFalse(repo.isNotCarResponse(jsonPayload))
    }

    @Test
    fun testNonCarImageDetectionBlankImage() {
        val blankBitmap = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        blankBitmap.eraseColor(Color.WHITE)
        val isNonCar = ImageUtils.isLikelyNonCarImage(blankBitmap)
        assertTrue("Pure blank image should be identified as non-car", isNonCar)
    }

    @Test
    fun testInvalidCarImageExceptionMessage() {
        val exception = InvalidCarImageException()
        assertEquals("Invalid image: Please provide a car image. Unable to process.", exception.message)
    }
}
