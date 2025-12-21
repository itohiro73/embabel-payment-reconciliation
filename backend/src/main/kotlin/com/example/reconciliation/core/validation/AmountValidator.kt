package com.example.reconciliation.core.validation

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import java.math.BigDecimal

/**
 * 金額検証（純粋関数）
 *
 * Constraint: I/O禁止、すべて引数で受け取る
 */
object AmountValidator {

    /**
     * デフォルトの許容誤差範囲
     * B2B振込では振込手数料が差し引かれることがあるため、許容範囲を設ける
     */
    val DEFAULT_TOLERANCE: BigDecimal = BigDecimal("1000")  // 1,000円

    /**
     * 金額が一致するか検証（完全一致）
     *
     * @param expected 期待値（請求額）
     * @param actual 実際の値（振込額）
     * @return Either<ValidationError, BigDecimal> - 成功時は実際の値、失敗時はエラー
     */
    fun validateExactMatch(
        expected: BigDecimal,
        actual: BigDecimal
    ): Either<ValidationError, BigDecimal> {
        return if (expected.compareTo(actual) == 0) {
            actual.right()
        } else {
            ValidationError.AmountMismatch(
                invoiceId = "",
                expected = expected.toPlainString(),
                actual = actual.toPlainString(),
                difference = (expected - actual).abs().toPlainString(),
                message = "Amount mismatch: expected ${expected.toPlainString()}, got ${actual.toPlainString()}"
            ).left()
        }
    }

    /**
     * 金額が許容範囲内で一致するか検証
     *
     * @param expected 期待値（請求額）
     * @param actual 実際の値（振込額）
     * @param tolerance 許容誤差（デフォルト: 1,000円）
     * @return Either<ValidationError, AmountMatchResult> - 成功時はマッチ結果、失敗時はエラー
     */
    fun validateWithTolerance(
        expected: BigDecimal,
        actual: BigDecimal,
        tolerance: BigDecimal = DEFAULT_TOLERANCE
    ): Either<ValidationError, AmountMatchResult> {
        require(tolerance >= BigDecimal.ZERO) { "Tolerance must be non-negative" }

        val difference = (expected - actual).abs()

        return when {
            difference.compareTo(BigDecimal.ZERO) == 0 -> {
                AmountMatchResult.ExactMatch(actual).right()
            }
            difference.compareTo(tolerance) <= 0 -> {
                AmountMatchResult.WithinTolerance(
                    expected = expected,
                    actual = actual,
                    difference = difference
                ).right()
            }
            else -> {
                ValidationError.AmountMismatch(
                    invoiceId = "",
                    expected = expected.toPlainString(),
                    actual = actual.toPlainString(),
                    difference = difference.toPlainString(),
                    message = "Amount difference ${difference.toPlainString()} exceeds tolerance ${tolerance.toPlainString()}"
                ).left()
            }
        }
    }
}

/**
 * 金額マッチング結果
 */
sealed class AmountMatchResult {
    /**
     * 完全一致
     */
    data class ExactMatch(val amount: BigDecimal) : AmountMatchResult()

    /**
     * 許容範囲内で一致（部分消込）
     */
    data class WithinTolerance(
        val expected: BigDecimal,
        val actual: BigDecimal,
        val difference: BigDecimal
    ) : AmountMatchResult()
}
