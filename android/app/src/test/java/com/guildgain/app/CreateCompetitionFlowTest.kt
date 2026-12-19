package com.guildgain.app

import com.guildgain.app.core.network.dto.CompetitionSummaryDto
import com.guildgain.app.core.network.dto.CreateCompetitionRequestDto
import com.guildgain.app.data.repository.GuildGainRepository
import com.guildgain.app.ui.competitions.CompetitionsViewModel
import com.guildgain.app.ui.competitions.CreateCompetitionFormInput
import com.guildgain.app.ui.competitions.CreateCompetitionFormResult
import com.guildgain.app.ui.competitions.buildCreateCompetitionRequest
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class CreateCompetitionFlowTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `buildCreateCompetitionRequest handles preset templates and progressive rules`() {
        val weekend10k = buildCreateCompetitionRequest(
            CreateCompetitionFormInput(
                templateId = "tpl-10k",
                name = "Weekend 10K Race",
                sportCategory = "RUNNING",
                metricType = "DISTANCE_KM",
                winCondition = "FIRST_TO_GOAL",
                targetText = "10",
                durationHoursText = "48",
            ),
        )
        assertTrue(weekend10k is CreateCompetitionFormResult.Valid)
        val req10k = (weekend10k as CreateCompetitionFormResult.Valid).request
        assertEquals("tpl-10k", req10k.templateId)
        assertEquals(10.0, req10k.targetValue)
        assertEquals(48, req10k.durationHours)
        assertNull(req10k.startTime)
        assertNull(req10k.endTime)

        val pushups = buildCreateCompetitionRequest(
            CreateCompetitionFormInput(
                templateId = "tpl-pushups",
                name = "365 Progressive Pushups",
                sportCategory = "STRENGTH",
                metricType = "REPS",
                winCondition = "DAILY_QUOTA_STREAK",
                unitLabel = "pushups",
                exerciseFilter = "Pushups",
                durationHoursText = "8736",
                startDateText = "2027-01-01",
                cadence = "DAILY",
                progType = "LINEAR",
                baseTargetText = "1",
                incrementText = "1",
                graceText = "3",
                timezone = "UTC",
            ),
        )
        assertTrue(pushups is CreateCompetitionFormResult.Valid)
        val reqPushups = (pushups as CreateCompetitionFormResult.Valid).request
        assertNull(reqPushups.targetValue)
        assertEquals("2027-01-01T00:00:00Z", reqPushups.startTime)
        assertNotNull(reqPushups.endTime)
        assertEquals("DAILY", reqPushups.rulesConfig?.cadence)
        assertEquals(1.0, reqPushups.rulesConfig?.progression?.baseTarget)
        assertEquals(1.0, reqPushups.rulesConfig?.progression?.increment)
    }

    @Test
    fun `buildCreateCompetitionRequest validates scratch inputs and optional targets`() {
        val blankName = buildCreateCompetitionRequest(
            CreateCompetitionFormInput(
                name = " ",
                sportCategory = "RUNNING",
                metricType = "DISTANCE_KM",
                winCondition = "FIRST_TO_GOAL",
                targetText = "10",
            ),
        )
        assertTrue(blankName is CreateCompetitionFormResult.Invalid)
        assertTrue((blankName as CreateCompetitionFormResult.Invalid).message.contains("name"))

        val missingGoalTarget = buildCreateCompetitionRequest(
            CreateCompetitionFormInput(
                name = "Sprint",
                sportCategory = "RUNNING",
                metricType = "DISTANCE_KM",
                winCondition = "FIRST_TO_GOAL",
                targetText = "",
            ),
        )
        assertTrue(missingGoalTarget is CreateCompetitionFormResult.Invalid)

        val optionalMostTarget = buildCreateCompetitionRequest(
            CreateCompetitionFormInput(
                name = "Monthly Grinder",
                sportCategory = "RUNNING",
                metricType = "DISTANCE_KM",
                winCondition = "MOST_IN_TIMEFRAME",
                targetText = "",
                durationHoursText = "720",
            ),
        )
        assertTrue(optionalMostTarget is CreateCompetitionFormResult.Valid)
        assertNull((optionalMostTarget as CreateCompetitionFormResult.Valid).request.targetValue)

        val badDate = buildCreateCompetitionRequest(
            CreateCompetitionFormInput(
                name = "Bad Date Run",
                sportCategory = "RUNNING",
                metricType = "DISTANCE_KM",
                winCondition = "MOST_IN_TIMEFRAME",
                startDateText = "2027-13-45",
            ),
        )
        assertTrue(badDate is CreateCompetitionFormResult.Invalid)
        assertTrue((badDate as CreateCompetitionFormResult.Invalid).message.contains("YYYY-MM-DD"))
    }

    @Test
    fun `buildCreateCompetitionRequest emits missed-day disqualification rules for all challenge types`() {
        val mostWithConsecutiveDq = buildCreateCompetitionRequest(
            CreateCompetitionFormInput(
                name = "30-Day Step War",
                sportCategory = "WALKING",
                metricType = "STEPS",
                winCondition = "MOST_IN_TIMEFRAME",
                durationHoursText = "720",
                dqEnabled = true,
                maxMissedDaysText = "3",
                missCountMode = "CONSECUTIVE",
            ),
        )
        assertTrue(mostWithConsecutiveDq is CreateCompetitionFormResult.Valid)
        val rulesMost = (mostWithConsecutiveDq as CreateCompetitionFormResult.Valid).request.rulesConfig
        assertNotNull(rulesMost)
        assertEquals(true, rulesMost?.eliminateOnMiss)
        assertEquals(3, rulesMost?.maxMissedDays)
        assertEquals("CONSECUTIVE", rulesMost?.missCountMode)
        assertEquals(2, rulesMost?.gracePeriods)

        val cadenceWithTotalDq = buildCreateCompetitionRequest(
            CreateCompetitionFormInput(
                name = "Daily Squats",
                sportCategory = "STRENGTH",
                metricType = "REPS",
                winCondition = "DAILY_QUOTA_STREAK",
                cadence = "DAILY",
                baseTargetText = "20",
                dqEnabled = true,
                maxMissedDaysText = "5",
                missCountMode = "TOTAL",
            ),
        )
        assertTrue(cadenceWithTotalDq is CreateCompetitionFormResult.Valid)
        val rulesCadence = (cadenceWithTotalDq as CreateCompetitionFormResult.Valid).request.rulesConfig
        assertEquals(true, rulesCadence?.eliminateOnMiss)
        assertEquals(5, rulesCadence?.maxMissedDays)
        assertEquals("TOTAL", rulesCadence?.missCountMode)
        assertEquals(4, rulesCadence?.gracePeriods)

        val invalidZero = buildCreateCompetitionRequest(
            CreateCompetitionFormInput(
                name = "Strict Steps",
                sportCategory = "WALKING",
                metricType = "STEPS",
                winCondition = "MOST_IN_TIMEFRAME",
                dqEnabled = true,
                maxMissedDaysText = "0",
            ),
        )
        assertTrue(invalidZero is CreateCompetitionFormResult.Invalid)

        val invalidText = buildCreateCompetitionRequest(
            CreateCompetitionFormInput(
                name = "Strict Steps",
                sportCategory = "WALKING",
                metricType = "STEPS",
                winCondition = "MOST_IN_TIMEFRAME",
                dqEnabled = true,
                maxMissedDaysText = "abc",
            ),
        )
        assertTrue(invalidText is CreateCompetitionFormResult.Invalid)
    }

    @Test
    fun `CompetitionsViewModel createCompetition submits, refreshes, and invokes onCreated`() = runTest {
        val repo = mockk<GuildGainRepository>()
        val created = CompetitionSummaryDto(
            id = "comp-123",
            creatorId = "user-1",
            name = "Weekend 10K Race",
            sportCategory = "RUNNING",
            metricType = "DISTANCE_KM",
            winCondition = "FIRST_TO_GOAL",
            targetValue = 10.0,
            startTime = "2027-01-01T00:00:00Z",
            endTime = "2027-01-03T00:00:00Z",
            status = "ACTIVE",
        )
        coEvery { repo.refreshCompetitions(any()) } returns Result.success(listOf(created))
        coEvery { repo.getTemplates() } returns Result.success(emptyList())
        coEvery { repo.refreshGuilds() } returns Result.success(emptyList())
        coEvery { repo.createCompetition(any()) } returns Result.success(created)

        val viewModel = CompetitionsViewModel(repo)
        advanceUntilIdle()

        var callbackId: String? = null
        val req = CreateCompetitionRequestDto(
            name = "Weekend 10K Race",
            sportCategory = "RUNNING",
            metricType = "DISTANCE_KM",
            winCondition = "FIRST_TO_GOAL",
            targetValue = 10.0,
            durationHours = 48,
        )
        viewModel.createCompetition(req) { id -> callbackId = id }
        advanceUntilIdle()

        coVerify(exactly = 1) { repo.createCompetition(req) }
        assertEquals("comp-123", callbackId)
        assertNull(viewModel.createError.value)
        assertEquals(false, viewModel.isSubmitting.value)
        assertEquals("Started Weekend 10K Race!", viewModel.message.value)
    }

    @Test
    fun `CompetitionsViewModel createCompetition surfaces parsed 400 validation errors`() = runTest {
        val repo = mockk<GuildGainRepository>()
        coEvery { repo.refreshCompetitions(any()) } returns Result.success(emptyList())
        coEvery { repo.getTemplates() } returns Result.success(emptyList())
        coEvery { repo.refreshGuilds() } returns Result.success(emptyList())

        val errorJson = """
            {"error":"Validation Error","details":{"formErrors":[],"fieldErrors":{"targetValue":["Expected number, received null"]}}}
        """.trimIndent()
        val httpException = HttpException(
            Response.error<CompetitionSummaryDto>(
                400,
                errorJson.toResponseBody("application/json".toMediaType()),
            ),
        )
        coEvery { repo.createCompetition(any()) } returns Result.failure(httpException)

        val viewModel = CompetitionsViewModel(repo)
        advanceUntilIdle()

        var callbackInvoked = false
        viewModel.createCompetition(
            CreateCompetitionRequestDto(
                name = "Broken Run",
                sportCategory = "RUNNING",
                metricType = "DISTANCE_KM",
                winCondition = "FIRST_TO_GOAL",
                durationHours = 48,
            ),
        ) { callbackInvoked = true }
        advanceUntilIdle()

        assertEquals(false, callbackInvoked)
        assertEquals(false, viewModel.isSubmitting.value)
        assertTrue(viewModel.createError.value?.contains("targetValue: Expected number, received null") == true)
        assertEquals(viewModel.createError.value, viewModel.message.value)
    }
}
