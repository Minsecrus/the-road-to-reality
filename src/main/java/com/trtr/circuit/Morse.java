package com.trtr.circuit;

import java.util.HashMap;
import java.util.Map;

/**
 * 莫尔斯电码（国际码，1865 年定的那一套）。一“嘀”是两刻，合每分钟十二个字，是当年报务员的及格速度。
 * 汉字照中文电报的老办法：每个字编成四位数，数字用短码拍。编号这里取自字符编码的后四位，不是标准电码本。
 */
public final class Morse {
    public static final int DIT = 2;
    private static final String[] LETTERS = {".-", "-...", "-.-.", "-..", ".", "..-.", "--.", "....", "..", ".---", "-.-", ".-..", "--",
            "-.", "---", ".--.", "--.-", ".-.", "...", "-", "..-", "...-", ".--", "-..-", "-.--", "--.."};
    private static final String[] DIGITS = {"-----", ".----", "..---", "...--", "....-", ".....", "-....", "--...", "---..", "----."};
    private static final String[] CUT = {"-", ".-", "..-", "...-", "....-", ".", "-....", "-...", "-..", "-."};
    private static final Map<String, Character> READ = new HashMap<>();
    private static final Map<Character, String> MARKS = Map.of('.', ".-.-.-", ',', "--..--", '?', "..--..", '/', "-..-.", '-', "-....-",
            '!', "-.-.--", ':', "---...", '=', "-...-", '\'', ".----.");

    static {
        for (char c = 'A'; c <= 'Z'; c++) READ.put(LETTERS[c - 'A'], c);
        for (char c = '0'; c <= '9'; c++) READ.put(DIGITS[c - '0'], c);
        MARKS.forEach((mark, code) -> READ.put(code, mark));
    }

    /** 一个字拍成几组点划，组与组隔一个字母的空当；空格返回空串。 */
    public static String[] groups(char c) {
        char upper = Character.toUpperCase(c);
        if (upper >= 'A' && upper <= 'Z') return new String[] {LETTERS[upper - 'A']};
        if (c >= '0' && c <= '9') return new String[] {DIGITS[c - '0']};
        if (MARKS.containsKey(c)) return new String[] {MARKS.get(c)};
        if (Character.isWhitespace(c)) return new String[0];
        String number = String.format(java.util.Locale.ROOT, "%04d", c % 10000);
        String[] groups = new String[4];
        for (int k = 0; k < 4; k++) groups[k] = CUT[number.charAt(k) - '0'];
        return groups;
    }

    /** 手拍出来的一组点划是哪个字；认不出是问号。 */
    public static char read(String code) {
        return READ.getOrDefault(code, '?');
    }

    private Morse() {}
}
