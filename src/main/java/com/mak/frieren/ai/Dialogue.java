package com.mak.frieren.ai;

import com.mak.frieren.entity.FrierenEntity;

import java.util.List;
import java.util.Optional;

/**
 * What you can actually talk to her about.
 *
 * Topics are gated by how much she likes you, and she remembers which ones you
 * have already been through — the first time is worth more than the tenth.
 */
public final class Dialogue {

    public record Topic(String id, int minAffinity, int firstGain) {

        public String labelKey() {
            return "frieren.talk." + id + ".label";
        }

        public String lineKey(Personality.Mood mood) {
            return "frieren.talk." + id + "." + mood.name().toLowerCase();
        }

        public String baseKey() {
            return "frieren.talk." + id;
        }
    }

    public static final List<Topic> TOPICS = List.of(
            new Topic("magic", -100, 2),
            new Topic("journey", -100, 1),
            new Topic("mimic", -100, 2),
            new Topic("death", 0, 2),
            new Topic("himmel", 30, 3),
            new Topic("you", 50, 4)
    );

    private Dialogue() {}

    public static Optional<Topic> byId(String id) {
        return TOPICS.stream().filter(t -> t.id().equals(id)).findFirst();
    }

    /** The topics she is willing to bring up right now. */
    public static List<Topic> available(FrierenEntity self) {
        int affinity = self.personality().affinity();
        return TOPICS.stream().filter(t -> affinity >= t.minAffinity()).toList();
    }
}
