package org.xcore.plugin.cloud.parser;

import lombok.RequiredArgsConstructor;
import org.checkerframework.checker.nullness.qual.NonNull;
import org.incendo.cloud.context.CommandContext;
import org.incendo.cloud.context.CommandInput;
import org.incendo.cloud.parser.ArgumentParseResult;
import org.incendo.cloud.parser.ArgumentParser;
import org.incendo.cloud.parser.ParserDescriptor;
import org.incendo.cloud.suggestion.BlockingSuggestionProvider;
import org.xcore.plugin.cloud.XCoreSender;
import org.xcore.plugin.cloud.exception.XCoreCommandException;
import org.xcore.plugin.service.TimeService;
import org.xcore.plugin.service.moderation.BanTerm;

import java.util.List;

@RequiredArgsConstructor
public class BanTermParser implements ArgumentParser<XCoreSender, BanTerm>, BlockingSuggestionProvider.Strings<XCoreSender> {
    private final TimeService timeService;

    public static ParserDescriptor<XCoreSender, BanTerm> parser(TimeService timeService) {
        return ParserDescriptor.of(new BanTermParser(timeService), BanTerm.class);
    }

    @Override
    public @NonNull ArgumentParseResult<BanTerm> parse(@NonNull CommandContext<XCoreSender> ctx, @NonNull CommandInput input) {
        BanTerm term = BanTerm.parse(input.readString(), timeService);
        return term == null
                ? ArgumentParseResult.failure(new XCoreCommandException(BanTerm.ERROR_KEY, BanTerm.errorArgs()))
                : ArgumentParseResult.success(term);
    }

    @Override
    public @NonNull Iterable<@NonNull String> stringSuggestions(@NonNull CommandContext<XCoreSender> commandContext,
                                                                @NonNull CommandInput input) {
        return List.of("1h", "1d", "1w", "30d", BanTerm.PERMANENT_WORD);
    }
}
