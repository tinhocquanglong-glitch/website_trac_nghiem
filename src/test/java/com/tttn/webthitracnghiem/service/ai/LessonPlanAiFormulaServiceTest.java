package com.tttn.webthitracnghiem.service.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestTemplate;

import static org.assertj.core.api.Assertions.assertThat;

class LessonPlanAiFormulaServiceTest {

    @Test
    void fallbackLocalFormatCorrectsCommonChemistryFormulas() {
        LessonPlanAiFormulaService service = new LessonPlanAiFormulaService(
                new ObjectMapper(), "", "gemini-3.5-flash-lite", "http://dummy", 5000);

        String raw = "Phản ứng: Fe + H2SO4 -> FeSO4 + H2 ^ và CaCO3 -> CaO + CO2 ^";
        String result = service.fallbackLocalFormat(raw);

        assertThat(result)
                .contains("H<sub>2</sub>SO<sub>4</sub>")
                .contains("FeSO<sub>4</sub>")
                .contains("CaCO<sub>3</sub>")
                .contains("CO<sub>2</sub>")
                .contains("→")
                .contains("↑");
    }

    @Test
    void fallbackLocalFormatHandlesMathPowersAndSubscripts() {
        LessonPlanAiFormulaService service = new LessonPlanAiFormulaService(
                new ObjectMapper(), "", "gemini-3.5-flash-lite", "http://dummy", 5000);

        String raw = "Giải phương trình x^2 - 4x + 3 = 0, với nghiệm x_1 = 1, x_2 = 3. Vận tốc v_0 = 10m/s, gia tốc a >= 0.";
        String result = service.fallbackLocalFormat(raw);

        assertThat(result)
                .contains("x<sup>2</sup>")
                .contains("x<sub>1</sub>")
                .contains("x<sub>2</sub>")
                .contains("v<sub>0</sub>")
                .contains("≥");
    }

    @Test
    void fallbackLocalFormatHandlesReversibleAndBiologySymbols() {
        LessonPlanAiFormulaService service = new LessonPlanAiFormulaService(
                new ObjectMapper(), "", "gemini-3.5-flash-lite", "http://dummy", 5000);

        String raw = "Phản ứng thuận nghịch N2 + 3H2 <=> 2NH3. Lai giống P: nam: Aa x nu: aa";
        String result = service.fallbackLocalFormat(raw);

        assertThat(result)
                .contains("⇌")
                .contains("♂")
                .contains("♀");
    }
}
