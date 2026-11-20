package ir.ArkByte.hamyar.common.exception;

import org.springframework.http.HttpStatusCode;

/**
 * 422 BIZ-010: a business rule rejected an otherwise well-formed request.
 */
public class BusinessRuleViolationException extends ApiException {

    public BusinessRuleViolationException(String message) {
        super(HttpStatusCode.valueOf(422), ErrorCodes.BUSINESS_RULE, message);
    }
}