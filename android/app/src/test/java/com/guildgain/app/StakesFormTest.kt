package com.guildgain.app

import com.guildgain.app.ui.competitions.CreateCompetitionFormInput
import com.guildgain.app.ui.competitions.CreateCompetitionFormResult
import com.guildgain.app.ui.competitions.buildCreateCompetitionRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StakesFormTest {
    private fun base(
        stakeType: String = "XP_ONLY",
        prize: String = "",
        penalty: String = "",
        amount: String = "",
        photo: String = "NONE",
    ) = CreateCompetitionFormInput(
        name = "Test challenge",
        sportCategory = "RUNNING",
        metricType = "DISTANCE_KM",
        winCondition = "MOST_IN_TIMEFRAME",
        targetText = "",
        stakeType = stakeType,
        prizeText = prize,
        penaltyText = penalty,
        stakeAmountText = amount,
        photoPolicy = photo,
    )

    @Test
    fun moneyStakeRequiresPositiveAmount() {
        val result = buildCreateCompetitionRequest(base(stakeType = "MONEY", amount = ""))
        assertTrue(result is CreateCompetitionFormResult.Invalid)
    }

    @Test
    fun moneyStakeIsSentWithCurrencyAndPhotoPolicy() {
        val result = buildCreateCompetitionRequest(base(stakeType = "MONEY", amount = "10", photo = "WEEKLY"))
        val req = (result as CreateCompetitionFormResult.Valid).request
        assertEquals("MONEY", req.stakeType)
        assertEquals(10.0, req.stakeAmount!!, 0.0)
        assertEquals("EUR", req.stakeCurrency)
        assertEquals("WEEKLY", req.photoPolicy)
    }

    @Test
    fun customStakeNeedsPrizeOrPenaltyAndDropsMoneyFields() {
        assertTrue(buildCreateCompetitionRequest(base(stakeType = "CUSTOM")) is CreateCompetitionFormResult.Invalid)
        val req = (buildCreateCompetitionRequest(base(stakeType = "CUSTOM", penalty = "50 burpees", amount = "5"))
            as CreateCompetitionFormResult.Valid).request
        assertEquals("50 burpees", req.penaltyText)
        assertNull(req.stakeAmount)
        assertNull(req.prizeText)
    }
}
