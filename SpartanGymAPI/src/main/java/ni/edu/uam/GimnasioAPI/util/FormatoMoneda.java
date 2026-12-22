package ni.edu.uam.GimnasioAPI.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

public final class FormatoMoneda {
    private FormatoMoneda() {}

    public static String normalizar(String moneda) {
        return "USD".equalsIgnoreCase(moneda == null ? "" : moneda.trim()) ? "USD" : "NIO";
    }

    public static String simbolo(String moneda) {
        return "USD".equals(normalizar(moneda)) ? "US$" : "C$";
    }

    public static String formato(BigDecimal monto, String moneda) {
        BigDecimal valor = monto == null ? BigDecimal.ZERO : monto;
        DecimalFormatSymbols simbolos = new DecimalFormatSymbols(Locale.US);
        simbolos.setGroupingSeparator(',');
        simbolos.setDecimalSeparator('.');
        DecimalFormat formato = new DecimalFormat("#,##0.00", simbolos);
        formato.setRoundingMode(RoundingMode.HALF_UP);
        return simbolo(moneda) + " " + formato.format(valor.setScale(2, RoundingMode.HALF_UP));
    }
}
