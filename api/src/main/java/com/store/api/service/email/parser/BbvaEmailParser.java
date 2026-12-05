package com.store.api.service.email.parser;

import com.store.api.model.enums.ChannelType;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Email parser for BBVA Peru transaction confirmations (cards, transfers, and Plin).
 * Restricts discovery to official BBVA domains and excludes promotional/statement emails.
 */
@Component
@Order(4)
public class BbvaEmailParser extends AbstractPlinBankEmailParser {

    private static final BankParserConfig CONFIG = new BankParserConfig(
            "BBVA",
            "BBVA",
            Set.of(
                    "bbva.com",
                    "avisos.bbva.com",
                    "notificaciones.bbva.com",
                    "bbva.pe",
                    "bbvacontinental.pe"
            ),
            List.of("from:bbva.com", "from:bbva.pe", "from:bbvacontinental.pe"),
            ChannelType.TARJETA_CREDITO_BBVA,
            ChannelType.TARJETA_DEBITO_BBVA,
            ChannelType.BBVA_TRANSFERENCIA,
            Pattern.compile(
                    "(?:token\\s+digital|clave\\s+(?:din[aá]mica|sms)|c[oó]digo\\s+de\\s+verificaci[oó]n|estado\\s+de\\s+cuenta|cambio\\s+de\\s+l[ií]mites|bloqueo\\s+de\\s+tarjeta|actualizaci[oó]n\\s+de\\s+datos|participa\\s+(?:por|en)\\s+(?:el\\s+)?sorteo)",
                    TEXT_FLAGS),
            buildInlineAmountPattern(true),
            buildExpenseConfirmationPattern(true),
            buildOwnCardPaymentPattern("bbva")
    );

    public BbvaEmailParser() {
        super(CONFIG);
    }
}
