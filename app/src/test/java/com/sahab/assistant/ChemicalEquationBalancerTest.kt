package com.sahab.assistant

import org.junit.Assert.assertTrue
import org.junit.Test

class ChemicalEquationBalancerTest {
    @Test fun acceptsEquationPrefixWithPoliteWordingAndUnicodeArrow() {
        val answer = ChemicalEquationBalancer.answer("وازن لي المعادلة: H₂ + O₂ → H₂O").orEmpty()
        assertTrue(answer.contains("2 H₂ + O₂ → 2 H₂O"))
    }

    @Test fun balancesWaterFormation() {
        val answer = ChemicalEquationBalancer.answer("وازن المعادلة H2 + O2 -> H2O").orEmpty()
        assertTrue(answer.contains("2 H₂ + O₂ → 2 H₂O"))
    }

    @Test fun balancesMethaneCombustion() {
        val answer = ChemicalEquationBalancer.answer("وازن CH4 + O2 -> CO2 + H2O").orEmpty()
        assertTrue(answer.contains("CH₄ + 2 O₂ → CO₂ + 2 H₂O"))
    }

    @Test fun balancesIronOxidation() {
        val answer = ChemicalEquationBalancer.answer("وازن Fe + O2 -> Fe2O3").orEmpty()
        assertTrue(answer.contains("4 Fe + 3 O₂ → 2 Fe₂O₃"))
    }

    @Test fun refusesReactionOutsideReviewedAllowlist() {
        val answer = ChemicalEquationBalancer.answer("وازن Na + H2O -> NaOH + H2").orEmpty()
        assertTrue(answer.contains("ليست ضمن قائمة"))
    }

    @Test fun ignoresNonBalancingQuestion() {
        val answer = ChemicalEquationBalancer.answer("ما هي الكثافة")
        assertTrue(answer == null)
    }
    @Test fun balancesAluminiumOxidation() {
        val answer = ChemicalEquationBalancer.answer("وازن Al + O2 -> Al2O3").orEmpty()
        assertTrue(answer.contains("4 Al + 3 O₂ → 2 Al₂O₃"))
    }

    @Test fun balancesAcidBaseNeutralization() {
        val answer = ChemicalEquationBalancer.answer("وازن H2SO4 + NaOH -> Na2SO4 + H2O").orEmpty()
        assertTrue(answer.contains("H₂SO₄ + 2 NaOH → Na₂SO₄ + 2 H₂O"))
    }

    @Test fun balancesCarbonateAcidReaction() {
        val answer = ChemicalEquationBalancer.answer("وازن Na2CO3 + HCl -> NaCl + H2O + CO2").orEmpty()
        assertTrue(answer.contains("Na₂CO₃ + 2 HCl → 2 NaCl + H₂O + CO₂"))
    }
}
