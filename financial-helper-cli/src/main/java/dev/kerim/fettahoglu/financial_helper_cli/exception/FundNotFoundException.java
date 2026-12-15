package dev.kerim.fettahoglu.financial_helper_cli.exception;

/** fonfiyat.com.tr fon kodunu bulamadığında (404) fırlatılır. */
public class FundNotFoundException extends RuntimeException {

    public FundNotFoundException(String fundCode, Throwable cause) {
        super("Fon bulunamadı: " + fundCode, cause);
    }
}
