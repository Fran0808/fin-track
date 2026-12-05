package com.store.api.service.email.parser;

import com.store.api.model.enums.ChannelType;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Email parser for Scotiabank Peru transaction confirmations (cards, transfers, and Plin).
 * Restricts discovery to official Scotiabank Peru domains and excludes promotional/statement emails.
 */
@Component
@Order(5)
public class ScotiabankEmailParser extends AbstractPlinBankEmailParser {

    private static final BankParserConfig CONFIG = new BankParserConfig(
            "SCOTIABANK",
            "Scotiabank",
            Set.of(
                    "scotiabank.com.pe",
                    "avisos.scotiabank.com.pe",
                    "notificaciones.scotiabank.com.pe",
                    "scotiabank.pe"
            ),
            List.of("from:scotiabank.com.pe", "from:scotiabank.pe"),
            ChannelType.TARJETA_CREDITO_SCOTIABANK,
            ChannelType.TARJETA_DEBITO_SCOTIABANK,
            ChannelType.SCOTIABANK_TRANSFERENCIA,
            Pattern.compile(
                    "(?:clave\\s+(?:token|din[aá]mica|sms)|c[oó]digo\\s+de\\s+verificaci[oó]n|estado\\s+de\\s+cuenta|cambio\\s+de\\s+l[ií]mites|bloqueo\\s+de\\s+tarjeta|actualizaci[oó]n\\s+de\\s+datos|participa\\s+(?:por|en)\\s+(?:el\\s+)?sorteo)",
                    TEXT_FLAGS),
            buildInlineAmountPattern(true),
            buildExpenseConfirmationPattern(true),
            buildOwnCardPaymentPattern("scotiabank")
    );

    public ScotiabankEmailParser() {
        super(CONFIG);
    }
}
