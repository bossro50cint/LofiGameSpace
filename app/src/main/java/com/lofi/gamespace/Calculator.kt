package com.lofi.gamespace

import java.math.BigDecimal
import java.math.MathContext

/** يحسب تعبيرًا مثل 2+3×4 مع أولوية الضرب والقسمة */
object Calculator {

    private val context = MathContext(12)
    private val token = Regex("\\d+(\\.\\d*)?|\\.\\d+|[+\\-×÷]")

    /** يعيد null إذا كان التعبير خاطئًا أو فيه قسمة على صفر */
    fun evaluate(expression: String): String? {
        val tokens = token.findAll(expression).map { it.value }.toList()
        if (tokens.isEmpty() || tokens.joinToString("") != expression) return null

        val numbers = mutableListOf<BigDecimal>()
        val operators = mutableListOf<String>()
        var expectNumber = true
        var negative = false

        for (item in tokens) {
            if (expectNumber) {
                if (item == "-" && !negative) {
                    negative = true
                    continue
                }
                var number = item.toBigDecimalOrNull() ?: return null
                if (negative) number = number.negate()
                negative = false

                val last = operators.lastOrNull()
                if (last == "×" || last == "÷") {
                    operators.removeAt(operators.lastIndex)
                    val left = numbers.removeAt(numbers.lastIndex)
                    if (last == "÷" && number.signum() == 0) return null
                    numbers.add(
                        if (last == "×") left.multiply(number, context) else left.divide(number, context)
                    )
                } else {
                    numbers.add(number)
                }
                expectNumber = false
            } else {
                if (item !in listOf("+", "-", "×", "÷")) return null
                operators.add(item)
                expectNumber = true
            }
        }
        if (expectNumber) return null

        var result = numbers.first()
        operators.forEachIndexed { index, operator ->
            val value = numbers[index + 1]
            result = if (operator == "+") result.add(value, context) else result.subtract(value, context)
        }
        return if (result.signum() == 0) "0" else result.stripTrailingZeros().toPlainString()
    }
}
