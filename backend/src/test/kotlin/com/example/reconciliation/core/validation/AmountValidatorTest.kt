package com.example.reconciliation.core.validation

import arrow.core.Either
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.should
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.beInstanceOf
import java.math.BigDecimal

class AmountValidatorTest : DescribeSpec({

    describe("AmountValidator.validateExactMatch") {
        it("should return Right when amounts match exactly") {
            val expected = BigDecimal("100000")
            val actual = BigDecimal("100000")

            val result = AmountValidator.validateExactMatch(expected, actual)

            result shouldBe Either.Right(actual)
        }

        it("should return Left when amounts do not match") {
            val expected = BigDecimal("100000")
            val actual = BigDecimal("99000")

            val result = AmountValidator.validateExactMatch(expected, actual)

            result should beInstanceOf<Either.Left<ValidationError.AmountMismatch>>()
        }

        it("should handle decimal precision correctly") {
            val expected = BigDecimal("100000.00")
            val actual = BigDecimal("100000")

            val result = AmountValidator.validateExactMatch(expected, actual)

            result shouldBe Either.Right(actual)
        }
    }

    describe("AmountValidator.validateWithTolerance") {
        it("should return ExactMatch when amounts are exactly the same") {
            val expected = BigDecimal("100000")
            val actual = BigDecimal("100000")

            val result = AmountValidator.validateWithTolerance(expected, actual)

            result shouldBe Either.Right(AmountMatchResult.ExactMatch(actual))
        }

        it("should return WithinTolerance when difference is within default tolerance") {
            val expected = BigDecimal("100000")
            val actual = BigDecimal("99500")  // 500円差

            val result = AmountValidator.validateWithTolerance(expected, actual)

            result should beInstanceOf<Either.Right<AmountMatchResult.WithinTolerance>>()
            result.map { matchResult ->
                matchResult shouldBe AmountMatchResult.WithinTolerance(
                    expected = expected,
                    actual = actual,
                    difference = BigDecimal("500")
                )
            }
        }

        it("should return WithinTolerance when difference equals tolerance") {
            val expected = BigDecimal("100000")
            val actual = BigDecimal("99000")  // 1,000円差（デフォルト許容値）

            val result = AmountValidator.validateWithTolerance(expected, actual)

            result should beInstanceOf<Either.Right<AmountMatchResult.WithinTolerance>>()
        }

        it("should return Left when difference exceeds tolerance") {
            val expected = BigDecimal("100000")
            val actual = BigDecimal("98000")  // 2,000円差

            val result = AmountValidator.validateWithTolerance(expected, actual)

            result should beInstanceOf<Either.Left<ValidationError.AmountMismatch>>()
        }

        it("should accept custom tolerance") {
            val expected = BigDecimal("100000")
            val actual = BigDecimal("98000")  // 2,000円差
            val tolerance = BigDecimal("2000")

            val result = AmountValidator.validateWithTolerance(expected, actual, tolerance)

            result should beInstanceOf<Either.Right<AmountMatchResult.WithinTolerance>>()
        }

        it("should handle actual > expected correctly") {
            val expected = BigDecimal("100000")
            val actual = BigDecimal("100500")  // 実際の方が多い

            val result = AmountValidator.validateWithTolerance(expected, actual)

            result should beInstanceOf<Either.Right<AmountMatchResult.WithinTolerance>>()
            result.map { matchResult ->
                (matchResult as AmountMatchResult.WithinTolerance).difference shouldBe BigDecimal("500")
            }
        }
    }
})
