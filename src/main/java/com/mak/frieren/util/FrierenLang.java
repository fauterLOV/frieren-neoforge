package com.mak.frieren.util;

import net.minecraft.network.chat.Component;

import java.util.IllegalFormatException;
import java.util.Locale;
import java.util.regex.Matcher;

/**
 * She speaks one language no matter what the game is set to.
 *
 * The words themselves live in an editable file — see {@link FrierenText}.
 * This class only fills in the placeholders and hands back a component.
 */
public final class FrierenLang {

    private FrierenLang() {}

    /** A line with its placeholders filled in. */
    public static Component line(String key, Object... args) {
        String raw = FrierenText.raw(key);
        if (raw == null) {
            // Unknown key: let the vanilla lookup deal with it.
            return Component.translatable(key, args);
        }
        return Component.literal(fill(raw, args));
    }

    /**
     * A spoken line with her name in front, without ever doubling it.
     *
     * Some lines in lines.txt already start with "Фрирен: ". Prepending the
     * speaker unconditionally used to produce "Фрирен: Фрирен: …".
     */
    public static Component speech(String name, String text) {
        String body = text == null ? "" : text.strip();
        if (name != null && !name.isBlank()) {
            body = body.replaceFirst("(?iu)^\\s*" + java.util.regex.Pattern.quote(name) + "\\s*[:\\-—]\\s*", "");
        }
        // Lines in lines.txt and model answers both like to wrap themselves in
        // quotes. With the speaker already in front, «…» only adds noise.
        body = body.replaceFirst("^[«\"“']+", "").replaceFirst("[»\"”']+$", "").strip();
        return line("frieren.speech", name, body);
    }

    /** The raw text, or null when the key is unknown. */
    public static String raw(String key) {
        return FrierenText.raw(key);
    }

    public static boolean has(String key) {
        return FrierenText.has(key);
    }

    /**
     * Fills both "%s" and positional "%1$s" placeholders. Falls back to plain
     * sequential substitution when the line and the arguments disagree.
     */
    private static String fill(String raw, Object... args) {
        if (args.length == 0) return raw;
        try {
            return String.format(Locale.ROOT, raw, args);
        } catch (IllegalFormatException e) {
            String out = raw;
            for (Object arg : args) {
                out = out.replaceFirst("%s", Matcher.quoteReplacement(String.valueOf(arg)));
            }
            return out;
        }
    }
}
