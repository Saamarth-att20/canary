package dev.canary.backend.parser;

import dev.canary.backend.model.SignalSource;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Registry that resolves a {@link SignalParser} for a given {@link SignalSource}.
 * Populated via constructor injection — Spring passes in every parser bean.
 *
 * @author Saamarth Attray
 */
@Component
public class ParserRegistry {

    private final Map<SignalSource, SignalParser> bySource = new EnumMap<>(SignalSource.class);

    public ParserRegistry(List<SignalParser> parsers) {
        for (SignalParser p : parsers) {
            bySource.put(p.source(), p);
        }
    }

    public Optional<SignalParser> forSource(SignalSource source) {
        return Optional.ofNullable(bySource.get(source));
    }
}
