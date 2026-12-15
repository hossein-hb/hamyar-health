package ir.ArkByte.hamyar.payment.service;

import java.util.Locale;

import ir.ArkByte.hamyar.common.exception.BusinessRuleViolationException;

/** Format and checksum validation only; it does not verify ownership or bank-account existence. */
public final class DoctorWithdrawalBankDetails {

    private DoctorWithdrawalBankDetails() { }

    public static MaskedDetails validateAndMask(String cardNumber, String iban) {
        String normalizedCard = normalizeDigits(cardNumber).replaceAll("[\\s-]", "");
        String normalizedIban = normalizeDigits(iban).replaceAll("[\\s-]", "")
                .toUpperCase(Locale.ROOT);
        if (!normalizedCard.matches("6[0-9]{15}") || !passesLuhn(normalizedCard)) {
            throw new BusinessRuleViolationException("شماره کارت معتبر نیست");
        }
        if (!normalizedIban.matches("IR[0-9]{24}") || !passesIbanChecksum(normalizedIban)) {
            throw new BusinessRuleViolationException("شماره شبای ایرانی معتبر نیست");
        }
        return new MaskedDetails("*".repeat(12) + normalizedCard.substring(12),
                "IR" + "*".repeat(20) + normalizedIban.substring(22));
    }

    static boolean passesLuhn(String digits) {
        int sum = 0;
        boolean doubleDigit = false;
        for (int index = digits.length() - 1; index >= 0; index--) {
            int digit = digits.charAt(index) - '0';
            if (doubleDigit) {
                digit *= 2;
                if (digit > 9) {
                    digit -= 9;
                }
            }
            sum += digit;
            doubleDigit = !doubleDigit;
        }
        return sum % 10 == 0;
    }

    static boolean passesIbanChecksum(String iban) {
        String rearranged = iban.substring(4) + iban.substring(0, 4);
        int remainder = 0;
        for (int index = 0; index < rearranged.length(); index++) {
            char character = rearranged.charAt(index);
            if (character >= '0' && character <= '9') {
                remainder = (remainder * 10 + character - '0') % 97;
            } else if (character >= 'A' && character <= 'Z') {
                int value = character - 'A' + 10;
                remainder = (remainder * 10 + value / 10) % 97;
                remainder = (remainder * 10 + value % 10) % 97;
            } else {
                return false;
            }
        }
        return remainder == 1;
    }

    private static String normalizeDigits(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder normalized = new StringBuilder(value.length());
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            if (character >= '\u06f0' && character <= '\u06f9') {
                character = (char) ('0' + character - '\u06f0');
            } else if (character >= '\u0660' && character <= '\u0669') {
                character = (char) ('0' + character - '\u0660');
            }
            normalized.append(character);
        }
        return normalized.toString();
    }

    public record MaskedDetails(String cardNumber, String iban) { }
}
