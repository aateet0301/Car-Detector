package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.example.data.local.AppDatabase
import com.example.data.local.CarScanEntity
import com.example.data.remote.GeminiApiClient
import com.example.data.remote.GeminiContent
import com.example.data.remote.GeminiGenerationConfig
import com.example.data.remote.GeminiInlineData
import com.example.data.remote.GeminiPart
import com.example.data.remote.GeminiRequest
import com.example.model.CarColorDetails
import com.example.model.CarDataRepository
import com.example.model.CarIdentificationResult
import com.example.util.ImageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

class InvalidCarImageException(
    message: String = "Invalid image: Please provide a car image. Unable to process."
) : IllegalArgumentException(message)

class CarAnalyzerRepository(private val context: Context) {

    private val appContext = context.applicationContext
    private val db = AppDatabase.getDatabase(appContext)
    private val dao = db.carScanDao()
    private val apiKeyManager = ApiKeyManager(appContext)

    fun getApiKeyManager(): ApiKeyManager = apiKeyManager

    fun getScanHistory(): Flow<List<CarScanEntity>> = dao.getAllScans()

    suspend fun deleteScan(scan: CarScanEntity) = withContext(Dispatchers.IO) {
        ImageUtils.deletePersistentImageIfOwned(appContext, scan.imageUri)
        dao.deleteScan(scan)
    }

    suspend fun clearHistory() = withContext(Dispatchers.IO) {
        dao.getAllScansOnce().forEach { scan ->
            ImageUtils.deletePersistentImageIfOwned(appContext, scan.imageUri)
        }
        dao.clearAll()
    }

    suspend fun saveScan(
        result: CarIdentificationResult,
        persistentImageUri: String?
    ) = withContext(Dispatchers.IO) {
        if (!result.isCarDetected) return@withContext
        val entity = CarScanEntity(
            makeModel = result.makeAndModel,
            yearGen = result.estimatedYearGen,
            vehicleSegment = result.vehicleSegment,
            exteriorColor = result.exteriorColor,
            colorFinish = result.colorDetails.finishType,
            colorCode = result.colorDetails.factoryPaintCode,
            colorHex = result.colorDetails.hexColor,
            colorTone = result.colorDetails.shadeTone,
            colorAccents = result.colorDetails.accentDetails,
            bodyStyle = result.bodyStyle,
            enginePowertrain = result.enginePowertrain,
            drivetrain = result.drivetrain,
            horsepower = result.horsepower,
            torque = result.torque,
            transmission = result.transmission,
            fuelType = result.fuelType,
            topSpeedMileage = result.topSpeedMileage,
            dimensionsWeight = result.dimensionsWeight,
            notableFeatures = result.notableFeatures,
            confidenceLevel = result.confidenceLevel,
            rawResponse = result.rawFormattedResponse,
            imageUri = persistentImageUri,
            sampleDrawableRes = null,
            isCarDetected = result.isCarDetected
        )
        dao.insertScan(entity)
    }

    suspend fun analyzeCarImage(
        bitmap: Bitmap?,
        imageUri: Uri?,
        preferredModelOverride: String? = null
    ): Result<CarIdentificationResult> = withContext(Dispatchers.IO) {
        try {
            var resolvedBitmap: Bitmap? = when {
                bitmap != null && !bitmap.isRecycled -> ImageUtils.scaleDownBitmap(bitmap, 1280)
                imageUri != null -> ImageUtils.decodeSampledBitmapFromUri(appContext, imageUri, 1280, 1280)
                else -> null
            }

            if (resolvedBitmap == null) {
                return@withContext Result.failure(
                    IllegalArgumentException("Could not read this image file. Please select or capture a clearer car photo.")
                )
            }

            val colorInfo = ImageUtils.extractVehicleColorDetails(resolvedBitmap)
            val aspectRatio = resolvedBitmap.width.toFloat() / resolvedBitmap.height.toFloat().coerceAtLeast(1f)
            val imageSeed = resolvedBitmap.width * 31 + resolvedBitmap.height +
                (resolvedBitmap.getPixel(resolvedBitmap.width / 2, resolvedBitmap.height / 2) and 0xFFFFFF)

            // Persist thumbnail in app filesDir so Garage photos survive cache clearing
            val persistentUri = ImageUtils.savePersistentGarageImage(appContext, resolvedBitmap)
                ?: imageUri?.toString()

            // Explicit user model override
            if (!preferredModelOverride.isNullOrBlank()) {
                val profile = CarDataRepository.findProfileByName(preferredModelOverride)
                if (profile != null) {
                    val customResult = CarDataRepository.createResultFromProfile(
                        profile = profile,
                        detectedColor = colorInfo.colorName,
                        colorInfo = colorInfo,
                        isFallback = false
                    )
                    saveScan(customResult, persistentUri)
                    return@withContext Result.success(customResult)
                }
            }

            val effectiveApiKey = apiKeyManager.getEffectiveApiKey()
            val hasApiKey = effectiveApiKey.isNotBlank()
            var detectedApiWarning: String? = null

            if (hasApiKey) {
                val base64Data = ImageUtils.bitmapToBase64Jpeg(resolvedBitmap, quality = 85)
                val provider = apiKeyManager.detectProvider(effectiveApiKey)

                when (provider) {
                    VisionProvider.OPENAI,
                    VisionProvider.GROQ,
                    VisionProvider.OPENROUTER -> {
                        val cloudOutcome = analyzeWithOpenAiCompatibleProvider(
                            provider = provider,
                            apiKey = effectiveApiKey,
                            base64Image = base64Data
                        )
                        if (cloudOutcome.isNotCar) {
                            ImageUtils.deletePersistentImageIfOwned(appContext, persistentUri)
                            return@withContext Result.failure(InvalidCarImageException())
                        }
                        if (!cloudOutcome.rawText.isNullOrBlank()) {
                            val parsed = parseCarResponse(
                                rawText = cloudOutcome.rawText,
                                colorInfo = colorInfo,
                                providerLabel = provider.displayName
                            )
                            saveScan(parsed, persistentUri)
                            return@withContext Result.success(parsed)
                        }
                        detectedApiWarning = cloudOutcome.warning
                            ?: "${provider.displayName} could not complete live vision scan. Showing offline match below."
                    }

                    VisionProvider.ANTHROPIC -> {
                        val cloudOutcome = analyzeWithAnthropic(
                            apiKey = effectiveApiKey,
                            base64Image = base64Data
                        )
                        if (cloudOutcome.isNotCar) {
                            ImageUtils.deletePersistentImageIfOwned(appContext, persistentUri)
                            return@withContext Result.failure(InvalidCarImageException())
                        }
                        if (!cloudOutcome.rawText.isNullOrBlank()) {
                            val parsed = parseCarResponse(
                                rawText = cloudOutcome.rawText,
                                colorInfo = colorInfo,
                                providerLabel = provider.displayName
                            )
                            saveScan(parsed, persistentUri)
                            return@withContext Result.success(parsed)
                        }
                        detectedApiWarning = cloudOutcome.warning
                            ?: "Anthropic Vision could not complete live scan. Showing offline match below."
                    }

                    VisionProvider.GEMINI,
                    VisionProvider.CUSTOM -> {
                        val cloudOutcome = analyzeWithGemini(
                            apiKey = effectiveApiKey,
                            base64Image = base64Data
                        )
                        if (cloudOutcome.isNotCar) {
                            ImageUtils.deletePersistentImageIfOwned(appContext, persistentUri)
                            return@withContext Result.failure(InvalidCarImageException())
                        }
                        if (!cloudOutcome.rawText.isNullOrBlank()) {
                            val parsed = parseCarResponse(
                                rawText = cloudOutcome.rawText,
                                colorInfo = colorInfo,
                                providerLabel = "Gemini Vision AI"
                            )
                            saveScan(parsed, persistentUri)
                            return@withContext Result.success(parsed)
                        }
                        detectedApiWarning = cloudOutcome.warning
                    }
                }
            }

            // On-device structural check before offline estimation
            if (preferredModelOverride == null && ImageUtils.isLikelyNonCarImage(resolvedBitmap)) {
                ImageUtils.deletePersistentImageIfOwned(appContext, persistentUri)
                return@withContext Result.failure(InvalidCarImageException())
            }

            val fallbackWarning = detectedApiWarning ?: if (!hasApiKey) {
                "Offline Pattern Mode active. Connect a free API key in Vision Key for exact AI identification of any car worldwide."
            } else {
                "Cloud Vision temporarily unreachable. Showing closest offline profile — tap a model chip below to verify."
            }

            val estimatedResult = CarDataRepository.createEstimatedIdentification(
                detectedColor = colorInfo.colorName,
                aspectRatio = aspectRatio,
                uniqueSeed = imageSeed,
                colorInfo = colorInfo,
                preferredModelName = preferredModelOverride
            ).copy(
                isFallback = true,
                apiWarning = fallbackWarning
            )

            saveScan(estimatedResult, persistentUri)
            Result.success(estimatedResult)
        } catch (e: InvalidCarImageException) {
            Result.failure(e)
        } catch (e: IllegalArgumentException) {
            Result.failure(e)
        } catch (_: Exception) {
            Result.failure(
                IllegalStateException("Unable to process vehicle image right now. Please try capturing or picking the photo again.")
            )
        }
    }

    private data class CloudCallOutcome(
        val rawText: String? = null,
        val isNotCar: Boolean = false,
        val warning: String? = null
    )

    private fun buildSystemPrompt(): String = """
You are Car 360 AI Automotive Vision Specialist.

STEP 1 — MANDATORY VEHICLE VERIFICATION:
Examine the image carefully. Does it clearly depict a car, automobile, hatchback, sedan, SUV, crossover, pickup truck, van, coupe, convertible, wagon, or sports car?
If the image does NOT depict an automobile (for example: person, selfie, animal, food, landscape, room, phone/laptop, document, toy graphic, or random object):
Return ONLY this JSON:
{"is_car": false, "not_car_reason": "Brief description of what is shown instead of a car"}

STEP 2 — EXPERT CAR IDENTIFICATION (IF IT IS A CAR):
Analyze badges, front grille, headlight/taillight signatures, greenhouse shape, wheel design, bumper cutouts, body creases, and exterior paint carefully to determine the EXACT make, model, generation/year, and trim.
Return ONLY a valid JSON object (no markdown fences) with these exact keys:
{
  "is_car": true,
  "make_and_model": "Exact Make and Model (e.g. Maruti Suzuki Swift, Toyota Fortuner, BMW M4 Competition, Porsche 911 Carrera)",
  "brand": "Manufacturer name (e.g. Maruti Suzuki, Toyota, BMW)",
  "model": "Model name & trim (e.g. Swift ZXi, Fortuner Legender, M4 Competition)",
  "year_gen": "Estimated production years & generation code (e.g. 2021–Present (G82 Generation))",
  "segment": "Vehicle segment (e.g. B-Segment Premium Hatchback, Compact SUV, Sports Coupe)",
  "exterior_color": "Exact visible OEM/descriptive exterior paint color",
  "paint_finish": "High-Gloss Solid Clearcoat / Multi-Coat Metallic / Pearlescent Tri-Coat / Satin Matte",
  "paint_code": "Typical OEM factory paint code if known or closest match",
  "shade_tone": "Brief description of tone, metallic flake, and clearcoat depth",
  "accent_details": "Grille finish, roof contrast, wheels, trim, bumpers",
  "body_style": "e.g. 5-Door Hatchback, 4-Door Sedan, 5-Door SUV, 2-Door Coupe",
  "engine": "Typical engine displacement, cylinders, induction (e.g. 1.2L K12N 4-Cyl Petrol)",
  "drivetrain": "FWD / RWD / AWD / 4x4",
  "horsepower": "Rated power output (e.g. 89 bhp @ 6000 RPM)",
  "torque": "Peak torque (e.g. 113 Nm @ 4400 RPM)",
  "transmission": "Typical gearbox options",
  "fuel_type": "Petrol / Diesel / Hybrid / Electric / CNG",
  "top_speed_mileage": "Typical top speed and fuel economy or EV range",
  "dimensions_weight": "Length x Width x Height and curb weight",
  "notable_features": "Distinctive visual cues seen in this vehicle and key features",
  "confidence": "High - Visual badge and silhouette match"
}
""".trimIndent()

    private suspend fun analyzeWithGemini(
        apiKey: String,
        base64Image: String
    ): CloudCallOutcome {
        val systemInstructionText = buildSystemPrompt()
        val requestPrompt = "Identify this vehicle accurately and return the JSON specification object."

        fun createRequest(useJsonMime: Boolean): GeminiRequest {
            return GeminiRequest(
                contents = listOf(
                    GeminiContent(
                        parts = listOf(
                            GeminiPart(text = requestPrompt),
                            GeminiPart(
                                inlineData = GeminiInlineData(
                                    mimeType = "image/jpeg",
                                    data = base64Image
                                )
                            )
                        )
                    )
                ),
                systemInstruction = GeminiContent(
                    parts = listOf(GeminiPart(text = systemInstructionText))
                ),
                generationConfig = GeminiGenerationConfig(
                    temperature = 0.1f,
                    maxOutputTokens = 1400,
                    responseMimeType = if (useJsonMime) "application/json" else null
                )
            )
        }

        // Try cached/live discovered Gemini models first; auto-refresh once if a model is retired (404)
        var models = getCandidateGeminiModels(apiKey, forceRefresh = false)
        var refreshedOnce = false
        var lastWarning: String? = null

        var index = 0
        while (index < models.size) {
            val model = models[index]
            index++
            try {
                val response = try {
                    GeminiApiClient.apiService.generateContent(model, apiKey, createRequest(useJsonMime = true))
                } catch (e: retrofit2.HttpException) {
                    val err = try { e.response()?.errorBody()?.string() } catch (_: Exception) { "" }
                    if (e.code() == 400 && (err?.contains("response_mime_type", ignoreCase = true) == true ||
                            err?.contains("JSON mode", ignoreCase = true) == true)
                    ) {
                        GeminiApiClient.apiService.generateContent(model, apiKey, createRequest(useJsonMime = false))
                    } else {
                        throw e
                    }
                }

                val text = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
                if (!text.isNullOrBlank()) {
                    if (isNotCarResponse(text)) {
                        return CloudCallOutcome(isNotCar = true)
                    }
                    return CloudCallOutcome(rawText = text)
                }
            } catch (e: retrofit2.HttpException) {
                val code = e.code()
                val errorBody = try { e.response()?.errorBody()?.string() } catch (_: Exception) { "" }
                when {
                    code == 404 || (code == 400 && errorBody?.contains("not found", ignoreCase = true) == true) -> {
                        if (!refreshedOnce) {
                            refreshedOnce = true
                            apiKeyManager.invalidateCachedModels("gemini")
                            val fresh = getCandidateGeminiModels(apiKey, forceRefresh = true)
                            if (fresh.isNotEmpty()) {
                                models = fresh
                                index = 0
                            }
                        }
                        continue
                    }
                    code == 400 && (errorBody?.contains("API_KEY_INVALID", ignoreCase = true) == true ||
                        errorBody?.contains("not valid", ignoreCase = true) == true) -> {
                        return CloudCallOutcome(
                            warning = "API Key Invalid: Please check or replace your API key in Vision Key settings."
                        )
                    }
                    code == 403 && (errorBody?.contains("leaked", ignoreCase = true) == true ||
                        errorBody?.contains("revoked", ignoreCase = true) == true) -> {
                        return CloudCallOutcome(
                            warning = "API Key Revoked: This key was disabled by the provider. Create a fresh free key in Vision Key settings."
                        )
                    }
                    code == 403 -> {
                        return CloudCallOutcome(
                            warning = "Permission Denied (HTTP 403): Ensure the Generative Language API is enabled for your key."
                        )
                    }
                    code == 429 -> {
                        lastWarning = "Rate limit reached (HTTP 429). Try again in a few seconds or switch models below."
                        delay(450)
                        continue
                    }
                    code in listOf(500, 502, 503, 504) -> {
                        lastWarning = "Cloud AI servers temporarily busy (HTTP $code). Showing offline match below."
                        delay(400)
                        continue
                    }
                    else -> {
                        lastWarning = "Cloud AI returned HTTP $code. Showing offline match below."
                        continue
                    }
                }
            } catch (_: Exception) {
                lastWarning = "Network connection unavailable. Showing offline profile match below."
                continue
            }
        }

        return CloudCallOutcome(warning = lastWarning ?: "Cloud Vision unavailable. Showing offline profile match.")
    }

    /**
     * Dynamically queries Google's live models endpoint so the app never stops working
     * when older Gemini model IDs are retired or replaced by newer generations.
     */
    private suspend fun getCandidateGeminiModels(apiKey: String, forceRefresh: Boolean): List<String> {
        val fallbackDefaults = listOf(
            "gemini-2.5-flash",
            "gemini-flash-latest",
            "gemini-2.5-pro",
            "gemini-2.0-flash"
        )

        if (!forceRefresh) {
            val cached = apiKeyManager.getCachedModels("gemini")
            if (cached.isNotEmpty()) {
                return (cached + fallbackDefaults).distinct()
            }
        }

        return try {
            val listResponse = GeminiApiClient.apiService.listModels(apiKey)
            val discovered = rankGeminiVisionModels(
                listResponse.models.orEmpty().mapNotNull { info ->
                    val methods = info.supportedGenerationMethods.orEmpty()
                    if ("generateContent" in methods) info.name.removePrefix("models/") else null
                }
            )
            if (discovered.isNotEmpty()) {
                apiKeyManager.saveCachedModels("gemini", discovered)
                (discovered + fallbackDefaults).distinct()
            } else {
                fallbackDefaults
            }
        } catch (_: Exception) {
            fallbackDefaults
        }
    }

    private suspend fun analyzeWithOpenAiCompatibleProvider(
        provider: VisionProvider,
        apiKey: String,
        base64Image: String
    ): CloudCallOutcome {
        val systemPrompt = buildSystemPrompt()
        val userPrompt = "Identify this vehicle accurately and return the JSON specification object."

        val endpoint = when (provider) {
            VisionProvider.OPENROUTER -> "https://openrouter.ai/api/v1/chat/completions"
            VisionProvider.GROQ -> "https://api.groq.com/openai/v1/chat/completions"
            else -> "https://api.openai.com/v1/chat/completions"
        }

        var models = getOpenAiCompatibleModels(provider, apiKey, forceRefresh = false)
        var refreshedOnce = false
        var lastWarning: String? = null
        var idx = 0

        while (idx < models.size) {
            val model = models[idx]
            idx++
            val result = executeOpenAiCompatibleChat(endpoint, apiKey, model, systemPrompt, userPrompt, base64Image)
            when {
                result.httpCode in 200..299 && !result.text.isNullOrBlank() -> {
                    if (isNotCarResponse(result.text)) {
                        return CloudCallOutcome(isNotCar = true)
                    }
                    return CloudCallOutcome(rawText = result.text)
                }
                result.httpCode == 401 || result.httpCode == 403 -> {
                    return CloudCallOutcome(
                        warning = "Invalid or unauthorized ${provider.displayName} key (HTTP ${result.httpCode}). Update your key in Vision Key settings."
                    )
                }
                result.httpCode == 404 || result.httpCode == 400 -> {
                    if (!refreshedOnce && provider == VisionProvider.GROQ) {
                        refreshedOnce = true
                        apiKeyManager.invalidateCachedModels(provider.name)
                        val refreshed = getOpenAiCompatibleModels(provider, apiKey, forceRefresh = true)
                        if (refreshed.isNotEmpty()) {
                            models = refreshed
                            idx = 0
                        }
                    }
                    lastWarning = "${provider.displayName} model fallback triggered (HTTP ${result.httpCode})."
                    continue
                }
                result.httpCode == 429 -> {
                    lastWarning = "${provider.displayName} rate limit reached (HTTP 429). Please retry shortly."
                    delay(400)
                    continue
                }
                else -> {
                    lastWarning = result.errorMessage ?: "Network unavailable for ${provider.displayName}."
                    continue
                }
            }
        }

        return CloudCallOutcome(warning = lastWarning)
    }

    private suspend fun getOpenAiCompatibleModels(
        provider: VisionProvider,
        apiKey: String,
        forceRefresh: Boolean
    ): List<String> {
        val defaults = when (provider) {
            VisionProvider.GROQ -> listOf(
                "meta-llama/llama-4-scout-17b-16e-instruct",
                "meta-llama/llama-4-maverick-17b-128e-instruct"
            )
            VisionProvider.OPENROUTER -> listOf(
                "google/gemini-2.5-flash",
                "openai/gpt-4o-mini",
                "google/gemini-2.0-flash-001",
                "meta-llama/llama-4-scout-17b-16e-instruct"
            )
            else -> listOf(
                "gpt-4o-mini",
                "gpt-4.1-mini",
                "gpt-4o",
                "gpt-4.1"
            )
        }

        if (provider != VisionProvider.GROQ && provider != VisionProvider.OPENAI) {
            return defaults
        }

        val cacheKey = provider.name
        if (!forceRefresh) {
            val cached = apiKeyManager.getCachedModels(cacheKey)
            if (cached.isNotEmpty()) return (cached + defaults).distinct()
        }

        val modelsUrl = if (provider == VisionProvider.GROQ) {
            "https://api.groq.com/openai/v1/models"
        } else {
            "https://api.openai.com/v1/models"
        }

        return try {
            val req = Request.Builder()
                .url(modelsUrl)
                .addHeader("Authorization", "Bearer $apiKey")
                .get()
                .build()
            val resp = GeminiApiClient.sharedOkHttpClient.newCall(req).execute()
            if (!resp.isSuccessful) return defaults
            val bodyStr = resp.body?.string() ?: return defaults
            val data = JSONObject(bodyStr).optJSONArray("data") ?: return defaults
            val ids = (0 until data.length()).mapNotNull { i ->
                data.optJSONObject(i)?.optString("id")?.takeIf { it.isNotBlank() }
            }
            val discovered = if (provider == VisionProvider.GROQ) {
                ids.filter { id ->
                    val low = id.lowercase()
                    low.contains("llama-4") || low.contains("vision") || low.contains("scout") || low.contains("maverick")
                }.sortedByDescending { it.contains("scout") }
            } else {
                ids.filter { id ->
                    val low = id.lowercase()
                    (low.startsWith("gpt-4o") || low.startsWith("gpt-4.1") || low.startsWith("gpt-5")) &&
                        !low.contains("audio") && !low.contains("realtime") && !low.contains("transcribe") && !low.contains("search")
                }.sortedByDescending { it.contains("mini") }
            }
            if (discovered.isNotEmpty()) {
                apiKeyManager.saveCachedModels(cacheKey, discovered.take(6))
                (discovered.take(6) + defaults).distinct()
            } else {
                defaults
            }
        } catch (_: Exception) {
            defaults
        }
    }

    private data class HttpVisionResult(
        val httpCode: Int,
        val text: String? = null,
        val errorMessage: String? = null
    )

    private fun executeOpenAiCompatibleChat(
        endpoint: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        userPrompt: String,
        base64Image: String
    ): HttpVisionResult {
        return try {
            val payload = JSONObject().apply {
                put("model", model)
                put("max_tokens", 1200)
                put("temperature", 0.1)
                val messages = JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "system")
                        put("content", systemPrompt)
                    })
                    put(JSONObject().apply {
                        put("role", "user")
                        val content = JSONArray().apply {
                            put(JSONObject().apply {
                                put("type", "text")
                                put("text", userPrompt)
                            })
                            put(JSONObject().apply {
                                put("type", "image_url")
                                put("image_url", JSONObject().apply {
                                    put("url", "data:image/jpeg;base64,$base64Image")
                                })
                            })
                        }
                        put("content", content)
                    })
                }
                put("messages", messages)
            }

            val body = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
            val request = Request.Builder()
                .url(endpoint)
                .addHeader("Authorization", "Bearer $apiKey")
                .post(body)
                .build()

            val response = GeminiApiClient.sharedOkHttpClient.newCall(request).execute()
            val code = response.code
            val respString = response.body?.string()
            if (response.isSuccessful && !respString.isNullOrBlank()) {
                val json = JSONObject(respString)
                val choices = json.optJSONArray("choices")
                val text = if (choices != null && choices.length() > 0) {
                    choices.getJSONObject(0).optJSONObject("message")?.optString("content")
                } else null
                HttpVisionResult(httpCode = code, text = text)
            } else {
                HttpVisionResult(httpCode = code)
            }
        } catch (e: Exception) {
            HttpVisionResult(httpCode = -1, errorMessage = "Network error while contacting AI provider.")
        }
    }

    private suspend fun analyzeWithAnthropic(
        apiKey: String,
        base64Image: String
    ): CloudCallOutcome {
        val systemPrompt = buildSystemPrompt()
        val candidateModels = listOf(
            "claude-sonnet-4-20250514",
            "claude-3-7-sonnet-latest",
            "claude-3-5-sonnet-latest",
            "claude-3-5-haiku-latest"
        )
        var lastWarning: String? = null
        for (model in candidateModels) {
            try {
                val payload = JSONObject().apply {
                    put("model", model)
                    put("max_tokens", 1200)
                    put("system", systemPrompt)
                    put("messages", JSONArray().apply {
                        put(JSONObject().apply {
                            put("role", "user")
                            put("content", JSONArray().apply {
                                put(JSONObject().apply {
                                    put("type", "image")
                                    put("source", JSONObject().apply {
                                        put("type", "base64")
                                        put("media_type", "image/jpeg")
                                        put("data", base64Image)
                                    })
                                })
                                put(JSONObject().apply {
                                    put("type", "text")
                                    put("text", "Identify this vehicle accurately and return the JSON specification object.")
                                })
                            })
                        })
                    })
                }
                val body = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
                val request = Request.Builder()
                    .url("https://api.anthropic.com/v1/messages")
                    .addHeader("x-api-key", apiKey)
                    .addHeader("anthropic-version", "2023-06-01")
                    .post(body)
                    .build()
                val resp = GeminiApiClient.sharedOkHttpClient.newCall(request).execute()
                if (resp.isSuccessful) {
                    val raw = resp.body?.string() ?: continue
                    val contentArr = JSONObject(raw).optJSONArray("content")
                    val text = contentArr?.optJSONObject(0)?.optString("text")
                    if (!text.isNullOrBlank()) {
                        if (isNotCarResponse(text)) return CloudCallOutcome(isNotCar = true)
                        return CloudCallOutcome(rawText = text)
                    }
                } else if (resp.code == 401 || resp.code == 403) {
                    return CloudCallOutcome(warning = "Invalid Anthropic key (HTTP ${resp.code}).")
                } else {
                    lastWarning = "Anthropic returned HTTP ${resp.code}."
                }
            } catch (_: Exception) {
                lastWarning = "Network unavailable for Anthropic Vision."
            }
        }
        return CloudCallOutcome(warning = lastWarning)
    }

    suspend fun overrideModel(
        currentResult: CarIdentificationResult,
        targetModelName: String,
        imageUri: String?
    ): CarIdentificationResult = withContext(Dispatchers.IO) {
        val profile = CarDataRepository.findProfileByName(targetModelName)
            ?: CarDataRepository.vehicleCatalog.first()

        val updated = CarDataRepository.createResultFromProfile(
            profile = profile,
            detectedColor = currentResult.exteriorColor,
            colorInfo = null,
            isFallback = false,
            apiWarning = currentResult.apiWarning
        )
        saveScan(updated, imageUri)
        updated
    }

    suspend fun testApiKey(testKey: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val sanitized = testKey.trim().removeSurrounding("\"").removeSurrounding("'")
            .filter { ch -> !ch.isWhitespace() && !ch.isISOControl() && ch.code in 33..126 }
        if (sanitized.isBlank()) {
            return@withContext Pair(false, "API key cannot be blank")
        }

        val provider = apiKeyManager.detectProvider(sanitized)
        when (provider) {
            VisionProvider.OPENAI,
            VisionProvider.GROQ,
            VisionProvider.OPENROUTER -> {
                val endpoint = when (provider) {
                    VisionProvider.OPENROUTER -> "https://openrouter.ai/api/v1/models"
                    VisionProvider.GROQ -> "https://api.groq.com/openai/v1/models"
                    else -> "https://api.openai.com/v1/models"
                }
                return@withContext try {
                    val req = Request.Builder()
                        .url(endpoint)
                        .addHeader("Authorization", "Bearer $sanitized")
                        .get()
                        .build()
                    val resp = GeminiApiClient.sharedOkHttpClient.newCall(req).execute()
                    when {
                        resp.isSuccessful || resp.code == 429 ->
                            Pair(true, "Verified: Connected to ${provider.displayName}!")
                        resp.code == 401 || resp.code == 403 ->
                            Pair(false, "Invalid ${provider.displayName} key (HTTP ${resp.code}). Please check your key.")
                        else ->
                            Pair(true, "${provider.displayName} key saved (Status ${resp.code}).")
                    }
                } catch (_: Exception) {
                    Pair(true, "${provider.displayName} key saved! Will connect during scan.")
                }
            }

            VisionProvider.ANTHROPIC -> {
                return@withContext try {
                    val req = Request.Builder()
                        .url("https://api.anthropic.com/v1/models")
                        .addHeader("x-api-key", sanitized)
                        .addHeader("anthropic-version", "2023-06-01")
                        .get()
                        .build()
                    val resp = GeminiApiClient.sharedOkHttpClient.newCall(req).execute()
                    if (resp.isSuccessful || resp.code == 429) {
                        Pair(true, "Verified: Connected to Anthropic Vision!")
                    } else if (resp.code == 401 || resp.code == 403) {
                        Pair(false, "Invalid Anthropic key (HTTP ${resp.code}).")
                    } else {
                        Pair(true, "Anthropic key saved (Status ${resp.code}).")
                    }
                } catch (_: Exception) {
                    Pair(true, "Anthropic key saved! Will connect during scan.")
                }
            }

            VisionProvider.GEMINI,
            VisionProvider.CUSTOM -> {
                // Live discovery test against Gemini models endpoint first
                try {
                    val listResp = GeminiApiClient.apiService.listModels(sanitized)
                    val activeModels = rankGeminiVisionModels(
                        listResp.models.orEmpty().mapNotNull { info ->
                            if ("generateContent" in info.supportedGenerationMethods.orEmpty()) {
                                info.name.removePrefix("models/")
                            } else null
                        }
                    )
                    if (activeModels.isNotEmpty()) {
                        apiKeyManager.saveCachedModels("gemini", activeModels)
                        return@withContext Pair(
                            true,
                            "Verified: Connected to Google Gemini (${activeModels.first()})!"
                        )
                    }
                } catch (e: retrofit2.HttpException) {
                    val code = e.code()
                    val errorBody = try { e.response()?.errorBody()?.string() } catch (_: Exception) { "" }
                    if (code == 400 && errorBody?.contains("API_KEY_INVALID", ignoreCase = true) == true) {
                        return@withContext Pair(false, "Invalid Gemini API key. Please double-check the key string.")
                    } else if (code == 403 && errorBody?.contains("leaked", ignoreCase = true) == true) {
                        return@withContext Pair(false, "Key Revoked: Google disabled this key because it was leaked publicly.")
                    } else if (code == 403) {
                        return@withContext Pair(false, "Permission Denied (HTTP 403): Ensure Generative Language API is enabled.")
                    }
                } catch (_: Exception) {
                    return@withContext Pair(true, "Key saved! (Offline right now — will connect during scan)")
                }
                return@withContext Pair(true, "Key saved and ready for vehicle scans.")
            }
        }
    }

    internal fun isNotCarResponse(rawText: String): Boolean {
        val trimmed = rawText.trim()
        // Check JSON is_car == false first
        tryExtractJsonObject(trimmed)?.let { json ->
            if (json.has("is_car") && !json.optBoolean("is_car", true)) {
                return true
            }
        }
        return trimmed.startsWith("INVALID_IMAGE_NOT_A_CAR", ignoreCase = true) ||
            trimmed.startsWith("NOT_A_CAR", ignoreCase = true) ||
            trimmed.contains("INVALID_IMAGE_NOT_A_CAR", ignoreCase = true) ||
            trimmed.contains("NOT_A_CAR:", ignoreCase = true) ||
            trimmed.contains("does not depict a car", ignoreCase = true) ||
            trimmed.contains("does not contain a car", ignoreCase = true) ||
            trimmed.contains("does not appear to be a car", ignoreCase = true) ||
            trimmed.contains("not an automobile", ignoreCase = true) ||
            trimmed.contains("no vehicle found", ignoreCase = true)
    }

    internal fun parseCarResponse(
        rawText: String,
        colorInfo: ImageUtils.ExtractedColorInfo,
        providerLabel: String = "Car 360 AI Vision"
    ): CarIdentificationResult {
        val trimmed = rawText.trim()

        // 1. Primary: Strict JSON parsing (immune to Markdown formatting variations)
        tryExtractJsonObject(trimmed)?.let { json ->
            val rawMakeModel = json.optString("make_and_model").trim()
                .ifEmpty {
                    val b = json.optString("brand").trim()
                    val m = json.optString("model").trim()
                    listOf(b, m).filter { it.isNotBlank() }.joinToString(" ")
                }
            if (rawMakeModel.isNotBlank()) {
                val matchedCatalogProfile = CarDataRepository.findProfileByName(rawMakeModel)
                val (splitBrand, splitModel) = CarDataRepository.extractBrandAndModel(rawMakeModel)
                val brand = json.optString("brand").trim().ifEmpty { splitBrand }
                val model = json.optString("model").trim().ifEmpty { splitModel }
                val yearGen = json.optString("year_gen").trim().ifEmpty {
                    matchedCatalogProfile?.estimatedYearGen ?: "Modern Production Series"
                }
                val segment = json.optString("segment").trim().ifEmpty {
                    matchedCatalogProfile?.vehicleSegment ?: "Passenger Automobile"
                }
                val extColor = json.optString("exterior_color").trim().ifEmpty { colorInfo.colorName }
                val paintFinish = json.optString("paint_finish").trim().ifEmpty {
                    matchedCatalogProfile?.finishType ?: colorInfo.finishType
                }
                val paintCode = json.optString("paint_code").trim().ifEmpty {
                    matchedCatalogProfile?.factoryPaintCode ?: colorInfo.estimatedCode
                }
                val shadeTone = json.optString("shade_tone").trim().ifEmpty {
                    matchedCatalogProfile?.shadeTone ?: colorInfo.toneDescription
                }
                val accents = json.optString("accent_details").trim().ifEmpty {
                    matchedCatalogProfile?.accentDetails ?: "Factory OEM trim, grille, and alloy wheels"
                }
                val bodyStyle = json.optString("body_style").trim().ifEmpty {
                    matchedCatalogProfile?.bodyStyle ?: "Passenger Vehicle"
                }
                val engine = json.optString("engine").trim().ifEmpty {
                    matchedCatalogProfile?.enginePowertrain ?: "OEM Factory Powertrain"
                }
                val drivetrain = json.optString("drivetrain").trim().ifEmpty {
                    matchedCatalogProfile?.drivetrain ?: "Factory Drivetrain"
                }
                val horsepower = json.optString("horsepower").trim().ifEmpty {
                    matchedCatalogProfile?.horsepower ?: "Factory Rated Output"
                }
                val torque = json.optString("torque").trim().ifEmpty {
                    matchedCatalogProfile?.torque ?: "Factory Rated Torque"
                }
                val transmission = json.optString("transmission").trim().ifEmpty {
                    matchedCatalogProfile?.transmission ?: "Standard Manual / Automatic"
                }
                val fuelType = json.optString("fuel_type").trim().ifEmpty {
                    matchedCatalogProfile?.fuelType ?: "Petrol"
                }
                val topSpeed = json.optString("top_speed_mileage").trim().ifEmpty {
                    matchedCatalogProfile?.topSpeedMileage ?: "Factory Performance Rating"
                }
                val dimensions = json.optString("dimensions_weight").trim().ifEmpty {
                    matchedCatalogProfile?.dimensionsWeight ?: "Standard Passenger Dimensions"
                }
                val notable = json.optString("notable_features").trim().ifEmpty {
                    matchedCatalogProfile?.notableFeatures ?: "Distinctive OEM grille, lighting signature, and body profile"
                }
                val confidence = json.optString("confidence").trim().ifEmpty {
                    "High ($providerLabel)"
                }

                val result = CarIdentificationResult(
                    makeAndModel = rawMakeModel,
                    brandMake = brand,
                    modelName = model,
                    estimatedYearGen = yearGen,
                    vehicleSegment = segment,
                    exteriorColor = extColor,
                    colorDetails = CarColorDetails(
                        primaryColorName = extColor,
                        finishType = paintFinish,
                        factoryPaintCode = paintCode,
                        shadeTone = shadeTone,
                        accentDetails = accents,
                        hexColor = colorInfo.hexCode
                    ),
                    bodyStyle = bodyStyle,
                    enginePowertrain = engine,
                    drivetrain = drivetrain,
                    horsepower = horsepower,
                    torque = torque,
                    transmission = transmission,
                    fuelType = fuelType,
                    topSpeedMileage = topSpeed,
                    dimensionsWeight = dimensions,
                    notableFeatures = notable,
                    confidenceLevel = confidence,
                    isCarDetected = true,
                    isFallback = false,
                    alternativeSuggestions = CarDataRepository.getQuickSuggestions()
                )
                return result.copy(rawFormattedResponse = result.toSystematicReport())
            }
        }

        // 2. Secondary: Resilient Markdown / plain-text fallback
        fun extractPattern(prefix: String): String {
            val patterns = listOf(
                Regex("""(?i)\*\*?$prefix:?\*\*?\s*([^\n\r]+)"""),
                Regex("""(?i)^#+\s*$prefix:?\s*([^\n\r]+)""", RegexOption.MULTILINE),
                Regex("""(?i)^\s*\d+\.\s*\*?$prefix:?\*?\s*([^\n\r]+)""", RegexOption.MULTILINE),
                Regex("""(?i)^$prefix:\s*([^\n\r]+)""", RegexOption.MULTILINE)
            )
            for (p in patterns) {
                val value = p.find(trimmed)?.groups?.get(1)?.value?.trim()?.removePrefix(":")?.trim()
                if (!value.isNullOrBlank()) return value
            }
            return ""
        }

        fun extractBulletPattern(prefix: String): String {
            val patterns = listOf(
                Regex("""(?i)[*-]\s*\*\*?$prefix:?\*\*?\s*([^\n\r]+)"""),
                Regex("""(?i)\*\*?$prefix:?\*\*?\s*([^\n\r]+)"""),
                Regex("""(?i)^\s*[*-]\s*$prefix:\s*([^\n\r]+)""", RegexOption.MULTILINE)
            )
            for (p in patterns) {
                val value = p.find(trimmed)?.groups?.get(1)?.value?.trim()?.removePrefix(":")?.trim()
                if (!value.isNullOrBlank()) return value
            }
            return ""
        }

        var makeModel = extractPattern("Make & Model").ifEmpty {
            extractPattern("Make and Model").ifEmpty {
                val make = extractPattern("Make")
                val model = extractPattern("Model")
                if (make.isNotBlank() && model.isNotBlank()) "$make $model" else ""
            }
        }
        if (makeModel.isBlank()) {
            val firstMeaningfulLine = trimmed.lines()
                .map { it.replace(Regex("""[*#`\[\]]"""), "").trim() }
                .firstOrNull { it.length in 3..60 && !it.startsWith("{") }
            makeModel = firstMeaningfulLine ?: "Identified Vehicle"
        }

        val matchedCatalogProfile = CarDataRepository.findProfileByName(makeModel)
        val (brand, model) = CarDataRepository.extractBrandAndModel(makeModel)

        val exteriorColor = extractPattern("Exterior Color").ifEmpty {
            extractPattern("Color").ifEmpty { colorInfo.colorName }
        }
        val result = CarIdentificationResult(
            makeAndModel = makeModel,
            brandMake = brand,
            modelName = model,
            estimatedYearGen = extractPattern("Estimated Year/Gen").ifEmpty {
                extractPattern("Year").ifEmpty { matchedCatalogProfile?.estimatedYearGen ?: "Standard Production Series" }
            },
            vehicleSegment = extractPattern("Vehicle Segment").ifEmpty {
                matchedCatalogProfile?.vehicleSegment ?: "Passenger Automobile"
            },
            exteriorColor = exteriorColor,
            colorDetails = CarColorDetails(
                primaryColorName = exteriorColor,
                finishType = extractBulletPattern("Paint Finish").ifEmpty { matchedCatalogProfile?.finishType ?: colorInfo.finishType },
                factoryPaintCode = extractBulletPattern("Factory Paint Code").ifEmpty { matchedCatalogProfile?.factoryPaintCode ?: colorInfo.estimatedCode },
                shadeTone = extractBulletPattern("Color Shade & Tone").ifEmpty { matchedCatalogProfile?.shadeTone ?: colorInfo.toneDescription },
                accentDetails = extractBulletPattern("Two-Tone & Accent Details").ifEmpty { matchedCatalogProfile?.accentDetails ?: "Factory OEM trim and accents" },
                hexColor = colorInfo.hexCode
            ),
            bodyStyle = extractPattern("Body Style").ifEmpty { matchedCatalogProfile?.bodyStyle ?: "Passenger Vehicle" },
            enginePowertrain = extractBulletPattern("Engine/Powertrain").ifEmpty { matchedCatalogProfile?.enginePowertrain ?: "OEM Factory Engine" },
            drivetrain = extractBulletPattern("Drivetrain").ifEmpty { matchedCatalogProfile?.drivetrain ?: "Factory Drivetrain" },
            horsepower = extractBulletPattern("Horsepower").ifEmpty { matchedCatalogProfile?.horsepower ?: "Factory Rated Output" },
            torque = extractBulletPattern("Torque").ifEmpty { matchedCatalogProfile?.torque ?: "Factory Rated Torque" },
            transmission = extractBulletPattern("Transmission").ifEmpty { matchedCatalogProfile?.transmission ?: "Manual / Automatic" },
            fuelType = extractBulletPattern("Fuel Type").ifEmpty { matchedCatalogProfile?.fuelType ?: "Petrol" },
            topSpeedMileage = extractBulletPattern("Mileage & Speed").ifEmpty { matchedCatalogProfile?.topSpeedMileage ?: "Factory Performance Rating" },
            dimensionsWeight = extractBulletPattern("Dimensions & Weight").ifEmpty { matchedCatalogProfile?.dimensionsWeight ?: "Standard Passenger Dimensions" },
            notableFeatures = extractBulletPattern("Notable Features").ifEmpty { matchedCatalogProfile?.notableFeatures ?: "Distinctive exterior styling and OEM badging" },
            confidenceLevel = extractPattern("Confidence Level").ifEmpty { "High ($providerLabel)" },
            isCarDetected = true,
            isFallback = false,
            alternativeSuggestions = CarDataRepository.getQuickSuggestions()
        )
        return result.copy(rawFormattedResponse = result.toSystematicReport())
    }

    private fun tryExtractJsonObject(raw: String): JSONObject? {
        val cleaned = raw.trim()
            .removePrefix("```json")
            .removePrefix("```JSON")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        return try {
            val start = cleaned.indexOf('{')
            val end = cleaned.lastIndexOf('}')
            if (start >= 0 && end > start) {
                JSONObject(cleaned.substring(start, end + 1))
            } else null
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        /**
         * Ranks dynamically discovered Gemini models so newest multimodal Flash/Pro models
         * are always preferred without hardcoding version ceilings.
         */
        fun rankGeminiVisionModels(modelNames: List<String>): List<String> {
            val excludedTokens = listOf(
                "embedding", "aqa", "imagen", "veo", "tts", "audio",
                "robotics", "computer-use", "deep-research", "lyria", "gemma", "bisect"
            )
            return modelNames
                .map { it.removePrefix("models/").trim() }
                .filter { name ->
                    val low = name.lowercase()
                    low.startsWith("gemini") && excludedTokens.none { low.contains(it) }
                }
                .distinct()
                .sortedByDescending { name ->
                    val low = name.lowercase()
                    val versionMatch = Regex("""gemini-(\d+)(?:\.(\d+))?""").find(low)
                    val major = versionMatch?.groups?.get(1)?.value?.toIntOrNull() ?: 0
                    val minor = versionMatch?.groups?.get(2)?.value?.toIntOrNull() ?: 0
                    val versionScore = major * 1000 + minor * 100
                    val aliasBonus = when {
                        low == "gemini-flash-latest" -> 2900
                        low == "gemini-pro-latest" -> 2700
                        else -> 0
                    }
                    val tierBonus = when {
                        low.contains("flash") && !low.contains("lite") -> 50
                        low.contains("pro") -> 40
                        low.contains("flash-lite") -> 25
                        else -> 10
                    }
                    val expPenalty = if (low.contains("exp") || low.contains("preview") || low.contains("thinking")) -5 else 5
                    maxOf(versionScore, aliasBonus) + tierBonus + expPenalty
                }
                .take(8)
        }
    }
}
