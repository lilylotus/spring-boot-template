package org.example.simple.algorithm;

import java.math.BigInteger;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** 验证十进制竖式乘法的精确结果、规范化输出和参数校验。 */
class BigIntegerMultiplicationTest {

    /** 验证异长操作数、符号组合、前导零及各种零值。 */
    @ParameterizedTest
    @CsvSource({
        "3009, 7, 21063",
        "7, 3009, 21063",
        "-00012, +003, -36",
        "-00012, -003, 36",
        "+00012, -003, -36",
        "+00012, +003, 36",
        "-000, -42, 0",
        "-42, +000, 0",
        "0, 0, 0"
    })
    void multipliesAndNormalizesDecimalOperands(String left, String right, String expected) {
        assertEquals(expected, BigIntegerMultiplication.multiply(left, right));
    }

    /** 全为 9 的两个超长操作数会产生连续多位进位。 */
    @Test
    void carriesAcrossDigitsBeyondLongRange() {
        int digits = 256;
        String operand = "9".repeat(digits);
        String expected = "9".repeat(digits - 1) + "8" + "0".repeat(digits - 1) + "1";

        assertEquals(expected, BigIntegerMultiplication.multiply(operand, operand));
    }

    /** 两个参数的位置均执行格式校验，包括与零相乘的情况。 */
    @ParameterizedTest
    @ValueSource(strings = {"", "+", "-", " 12", "12 ", "1\t2", "1.2", "1e3", "12-3", "--1", "１２"})
    void rejectsMalformedOperandsEvenWhenOtherOperandIsZero(String malformed) {
        assertThrows(IllegalArgumentException.class, () -> BigIntegerMultiplication.multiply(malformed, "2"));
        assertThrows(IllegalArgumentException.class, () -> BigIntegerMultiplication.multiply("2", malformed));
        assertThrows(IllegalArgumentException.class, () -> BigIntegerMultiplication.multiply(malformed, "0"));
        assertThrows(IllegalArgumentException.class, () -> BigIntegerMultiplication.multiply("0", malformed));
    }

    /** 空引用按参数异常返回，放在零因子的任一侧时同样校验。 */
    @Test
    void rejectsNullOperandsInEitherPosition() {
        assertThrows(NullPointerException.class, () -> BigIntegerMultiplication.multiply(null, "0"));
        assertThrows(NullPointerException.class, () -> BigIntegerMultiplication.multiply("0", null));
    }

    /** 使用固定种子与 JDK 精确整数乘法对照。 */
    @Test
    void matchesBigIntegerForRandomOperands() {
        Random random = new Random(20261230);
        for (int index = 0; index < 400; index++) {
            String left = randomDecimal(random);
            String right = randomDecimal(random);
            String expected = new BigInteger(left).multiply(new BigInteger(right)).toString();

            assertEquals(expected, BigIntegerMultiplication.multiply(left, right), () -> left + " × " + right);
        }
    }

    /** 生成带可选符号、长度各异的十进制操作数。 */
    private static String randomDecimal(Random random) {
        int length = random.nextInt(120) + 1;
        StringBuilder operand = new StringBuilder(length + 1);
        int sign = random.nextInt(3);
        if (sign == 1) {
            operand.append('+');
        } else if (sign == 2) {
            operand.append('-');
        }
        for (int index = 0; index < length; index++) {
            operand.append(random.nextInt(10));
        }
        return operand.toString();
    }
}
