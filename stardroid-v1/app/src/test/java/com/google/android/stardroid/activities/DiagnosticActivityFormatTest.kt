package com.google.android.stardroid.activities

import com.google.common.truth.Truth.assertThat
import java.util.Locale
import org.junit.Test

class DiagnosticActivityFormatTest {

    @Test
    fun formatArrayValues_nullOrEmpty_returnsEmptyStringWithoutThrowing() {
        assertThat(DiagnosticActivity.formatArrayValues(null)).isEmpty()
        assertThat(DiagnosticActivity.formatArrayValues(floatArrayOf())).isEmpty()
    }

    @Test
    fun formatArrayValues_singleAndMultipleValues_formatsWithDotDecimalInCommaLocale() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)
            assertThat(DiagnosticActivity.formatArrayValues(floatArrayOf(1.234f)))
                .isEqualTo("1.23")
            assertThat(DiagnosticActivity.formatArrayValues(floatArrayOf(1.234f, -4.5f, 0.0f)))
                .isEqualTo("1.23,-4.50,0.00")
        } finally {
            Locale.setDefault(previous)
        }
    }
}
