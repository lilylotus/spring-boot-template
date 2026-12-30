package org.example.simple.algorithm;

import java.util.Objects;

/**
 * 使用十进制竖式计算大整数乘积，操作数与结果均使用字符串表示。
 * <p>
 * 设两个操作数的有效位数分别为 {@code m} 和 {@code n}，乘法耗时 O(mn)，计算及输出空间为 O(m+n)。
 * 格式校验另对原始输入各扫描一次。
 */
public final class BigIntegerMultiplication {

    /** 工具类通过静态方法使用。 */
    private BigIntegerMultiplication() {
    }

    /**
     * 计算两个有符号十进制整数的精确乘积。
     *
     * @param left 左操作数，可包含前置正负号及前导零
     * @param right 右操作数，可包含前置正负号及前导零
     * @return 规范化的十进制乘积，负数带负号，零统一返回 {@code "0"}
     * @throws NullPointerException 任一操作数为 {@code null} 时抛出
     * @throws IllegalArgumentException 任一输入不符合十进制整数格式时抛出
     * @throws ArithmeticException 两个有效位数之和超出数组索引可表示范围时抛出
     */
    public static String multiply(String left, String right) {
        int leftStart = firstSignificantDigit(left, "左操作数");
        int rightStart = firstSignificantDigit(right, "右操作数");
        // 两个操作数均先通过校验，零因子不会掩盖另一侧的格式错误。
        if (leftStart == left.length() || rightStart == right.length()) {
            return "0";
        }

        int[] product = multiplyDigits(left, leftStart, right, rightStart);
        boolean negative = (left.charAt(0) == '-') != (right.charAt(0) == '-');
        return formatProduct(product, negative);
    }

    /** 校验全部输入，并返回首个非零数字的位置。零值返回字符串长度。 */
    private static int firstSignificantDigit(String operand, String name) {
        Objects.requireNonNull(operand, name + "不能为空");
        if (operand.isEmpty()) {
            throw new IllegalArgumentException(name + "至少需要一位十进制数字");
        }
        char first = operand.charAt(0);
        int start = first == '+' || first == '-' ? 1 : 0;
        int length = operand.length();
        if (start == length) {
            throw new IllegalArgumentException(name + "至少需要一位十进制数字");
        }
        int significant = length;
        for (int index = start; index < length; index++) {
            char digit = operand.charAt(index);
            if (digit < '0' || digit > '9') {
                throw new IllegalArgumentException(name + "包含非十进制数字字符");
            }
            if (significant == length && digit != '0') {
                significant = index;
            }
        }
        return significant;
    }

    /** 从低位向高位累加各行部分积，并保留当前行的进位。 */
    private static int[] multiplyDigits(String left, int leftStart, String right, int rightStart) {
        int rightDigits = right.length() - rightStart;
        int[] product = new int[Math.addExact(left.length() - leftStart, rightDigits)];
        for (int leftIndex = left.length() - 1; leftIndex >= leftStart; leftIndex--) {
            int leftDigit = left.charAt(leftIndex) - '0';
            int resultIndex = leftIndex - leftStart + rightDigits;
            int carry = 0;
            for (int rightIndex = right.length() - 1; rightIndex >= rightStart; rightIndex--) {
                int rightDigit = right.charAt(rightIndex) - '0';
                // 当前结果位及进位均不大于 9，单步累加最多为 99。
                int sum = product[resultIndex] + leftDigit * rightDigit + carry;
                product[resultIndex] = sum % 10;
                carry = sum / 10;
                resultIndex--;
            }
            // 此位置在先前各行的写入范围之外，可直接写入当前行的最终进位。
            product[resultIndex] = carry;
        }
        return product;
    }

    /** 跳过最高位多余的零，并按乘积符号拼接十进制输出。 */
    private static String formatProduct(int[] product, boolean negative) {
        int start = 0;
        while (start < product.length - 1 && product[start] == 0) {
            start++;
        }
        StringBuilder result = new StringBuilder(product.length - start + (negative ? 1 : 0));
        if (negative) {
            result.append('-');
        }
        for (int index = start; index < product.length; index++) {
            result.append((char) ('0' + product[index]));
        }
        return result.toString();
    }
}
