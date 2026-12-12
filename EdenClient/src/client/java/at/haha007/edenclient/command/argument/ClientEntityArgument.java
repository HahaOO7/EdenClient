package at.haha007.edenclient.command.argument;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;

import java.util.*;
import java.util.concurrent.CompletableFuture;

public class ClientEntityArgument implements ArgumentType<ClientEntityArgument.Selector> {
    private static final Collection<String> EXAMPLES = List.of(
            "Player", "0123", "@e", "@e[type=foo]", "dd12be42-52a9-4a91-a8a1-11c01849e498"
    );
    public static final SimpleCommandExceptionType TOO_MANY_ENTITIES_EXCEPTION =
            new SimpleCommandExceptionType(Component.translatable("argument.entity.toomany"));
    public static final SimpleCommandExceptionType TOO_MANY_PLAYERS_EXCEPTION =
            new SimpleCommandExceptionType(Component.translatable("argument.player.toomany"));
    public static final SimpleCommandExceptionType PLAYER_SELECTOR_HAS_ENTITIES_EXCEPTION =
            new SimpleCommandExceptionType(Component.translatable("argument.player.entities"));
    public static final SimpleCommandExceptionType ENTITY_NOT_FOUND_EXCEPTION =
            new SimpleCommandExceptionType(Component.translatable("argument.entity.notfound.entity"));
    public static final SimpleCommandExceptionType PLAYER_NOT_FOUND_EXCEPTION =
            new SimpleCommandExceptionType(Component.translatable("argument.entity.notfound.player"));
    public static final SimpleCommandExceptionType UNKNOWN_SELECTOR_EXCEPTION =
            new SimpleCommandExceptionType(Component.translatable("argument.entity.selector.unknown"));

    private final boolean singleTarget;
    private final boolean playersOnly;

    protected ClientEntityArgument(boolean singleTarget, boolean playersOnly) {
        this.singleTarget = singleTarget;
        this.playersOnly = playersOnly;
    }

    public static ClientEntityArgument entity() {
        return new ClientEntityArgument(true, false);
    }

    public static ClientEntityArgument entities() {
        return new ClientEntityArgument(false, false);
    }

    public static ClientEntityArgument player() {
        return new ClientEntityArgument(true, true);
    }

    public static ClientEntityArgument players() {
        return new ClientEntityArgument(false, true);
    }

    public static Entity getEntity(CommandContext<ClientSuggestionProvider> context, String name) throws CommandSyntaxException {
        return context.getArgument(name, Selector.class).findSingleEntity();
    }

    @Override
    public Selector parse(StringReader reader) throws CommandSyntaxException {
        String token = reader.readString();
        if (token.startsWith("@")) {
            if (token.length() < 2 || selectorType(token) == 0) {
                throw UNKNOWN_SELECTOR_EXCEPTION.createWithContext(reader);
            }
        }
        return new Selector(token, singleTarget, playersOnly);
    }

    @Override
    public <S> CompletableFuture<Suggestions> listSuggestions(CommandContext<S> context, SuggestionsBuilder builder) {
        if (context.getSource() instanceof SharedSuggestionProvider provider) {
            SharedSuggestionProvider.suggest(provider.getOnlinePlayerNames(), builder);
        }
        builder.suggest("@p");
        builder.suggest("@s");
        builder.suggest("@a");
        builder.suggest("@r");
        builder.suggest("@e");
        builder.suggest("@n");
        return builder.buildFuture();
    }

    @Override
    public Collection<String> getExamples() {
        return EXAMPLES;
    }

    private static char selectorType(String token) {
        return token.length() > 1 ? token.charAt(1) : 0;
    }

    public static final class Selector {
        private final String token;
        private final boolean singleTarget;
        private final boolean playersOnly;

        private Selector(String token, boolean singleTarget, boolean playersOnly) {
            this.token = token;
            this.singleTarget = singleTarget;
            this.playersOnly = playersOnly;
        }

        public Entity findSingleEntity() throws CommandSyntaxException {
            List<? extends Entity> entities = List.copyOf(findEntities());
            if (entities.isEmpty()) {
                throw notFoundException().create();
            }
            if (entities.size() > 1) {
                throw tooManyException().create();
            }
            return entities.getFirst();
        }

        public Collection<? extends Entity> findEntities() {
            Minecraft minecraft = Minecraft.getInstance();
            LocalPlayer player = minecraft.player;
            ClientLevel level = minecraft.level;
            if (player == null || level == null) {
                return Collections.emptyList();
            }

            String selector = selectorPart();
            if (!selector.startsWith("@")) {
                return findByNameOrUuid(level, player, selector);
            }

            if (playersOnly && selector.charAt(1) == 'e' || playersOnly && selector.charAt(1) == 'n') {
                return Collections.emptyList();
            }

            return switch (selector.charAt(1)) {
                case 's' -> Collections.singletonList(player);
                case 'p' -> nearest(level.players().stream().filter(candidate -> candidate != player), player);
                case 'a' -> new ArrayList<>(level.players());
                case 'r' -> randomPlayer(level.players());
                case 'e', 'n' -> nearest(entityStream(level).filter(candidate -> candidate != player), player);
                default -> Collections.emptyList();
            };
        }

        private String selectorPart() {
            int optionsStart = token.indexOf('[');
            return optionsStart < 0 ? token : token.substring(0, optionsStart);
        }

        private List<? extends Entity> findByNameOrUuid(ClientLevel level, LocalPlayer player, String value) {
            UUID uuid = parseUuid(value);
            if (uuid != null) {
                if (player.getUUID().equals(uuid)) {
                    return Collections.singletonList(player);
                }
                return entityStream(level)
                        .filter(entity -> entity.getUUID().equals(uuid))
                        .toList();
            }

            List<Entity> matches = new ArrayList<>();
            for (AbstractClientPlayer candidate : level.players()) {
                if (candidate.getName().getString().equalsIgnoreCase(value)) {
                    matches.add(candidate);
                }
            }
            if (matches.isEmpty() && !playersOnly) {
                entityStream(level)
                        .filter(candidate -> candidate.getName().getString().equalsIgnoreCase(value))
                        .forEach(matches::add);
            }
            return matches;
        }

        private static java.util.stream.Stream<Entity> entityStream(ClientLevel level) {
            return java.util.stream.StreamSupport.stream(level.entitiesForRendering().spliterator(), false);
        }

        private static UUID parseUuid(String value) {
            try {
                return UUID.fromString(value);
            } catch (IllegalArgumentException ignored) {
                return null;
            }
        }

        private static <T extends Entity> List<Entity> nearest(java.util.stream.Stream<T> candidates, LocalPlayer player) {
            return candidates
                    .min(Comparator.comparingDouble(candidate -> candidate.distanceToSqr(player)))
                    .<List<Entity>>map(List::of)
                    .orElse(Collections.emptyList());
        }

        private static List<Entity> randomPlayer(List<? extends AbstractClientPlayer> players) {
            if (players.isEmpty()) {
                return Collections.emptyList();
            }
            int index = java.util.concurrent.ThreadLocalRandom.current().nextInt(players.size());
            return List.of(players.get(index));
        }

        private SimpleCommandExceptionType notFoundException() {
            return playersOnly ? PLAYER_NOT_FOUND_EXCEPTION : ENTITY_NOT_FOUND_EXCEPTION;
        }

        private SimpleCommandExceptionType tooManyException() {
            return playersOnly ? TOO_MANY_PLAYERS_EXCEPTION : TOO_MANY_ENTITIES_EXCEPTION;
        }
    }
}
