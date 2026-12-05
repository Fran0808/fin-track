package com.store.api.service.email.parser;

import com.store.api.model.enums.ChannelType;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Email parser for Interbank Peru transaction confirmations (cards, transfers, and Plin).
 * Restricts discovery to official Interbank domains and excludes promotional/statement senders.
 */
@Component
@Order(3)
public class InterbankEmailParser extends AbstractPlinBankEmailParser {

    private static final BankParserConfig CONFIG = new BankParserConfig(
            "INTERBANK",
            "Interbank",
            Set.of(
                    "interbank.pe",
                    "tiendas.interbank.pe",
                    "avisos.interbank.pe",
                    "interbank.com.pe",
                    "netinterbank.com.pe"
            ),
            List.of("from:interbank.pe", "from:interbank.com.pe", "from:netinterbank.com.pe"),
            ChannelType.TARJETA_CREDITO_INTERBANK,
            ChannelType.TARJETA_DEBITO_INTERBANK,
            ChannelType.INTERBANK_TRANSFERENCIA,
            Pattern.compile(
                    "(?:clave\\s+din[aá]mica|c[oó]digo\\s+de\\s+verificaci[oó]n|estado\\s+de\\s+cuenta|cambio\\s+de\\s+l[ií]mites|bloqueo\\s+de\\s+tarjeta|actualizaci[oó]n\\s+de\\s+datos|participa\\s+(?:por|en)\\s+(?:el\\s+)?sorteo)",
                    TEXT_FLAGS),
            buildInlineAmountPattern(false),
            buildExpenseConfirmationPattern(false),
            buildOwnCardPaymentPattern("interbank")
    );

    public InterbankEmailParser() {
        super(CONFIG);
    }
}
