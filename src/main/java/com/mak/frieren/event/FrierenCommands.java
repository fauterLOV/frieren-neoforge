package com.mak.frieren.event;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.ai.FrierenAi;
import com.mak.frieren.config.StaffSpellConfig;
import com.mak.frieren.entity.FrierenEntity;
import com.mak.frieren.entity.Outfit;
import com.mak.frieren.entity.FrierenSpawner;
import com.mak.frieren.util.FrierenText;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * The clickable half of the conversation.
 *
 * Chat entries call /frieren talk <topic>, so the whole dialogue system works
 * without a single custom screen.
 */
@EventBusSubscriber(modid = FrierenMod.MOD_ID)
public final class FrierenCommands {

    private FrierenCommands() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();

        dispatcher.register(Commands.literal("frieren")
                .then(Commands.literal("talk")
                        .then(Commands.argument("topic", StringArgumentType.word())
                                .executes(FrierenCommands::talk)))
                .then(Commands.literal("topics")
                        .executes(FrierenCommands::topics))
                .then(Commands.literal("reload")
                        .executes(FrierenCommands::reload))
                .then(Commands.literal("ai")
                        .executes(FrierenCommands::ai)
                        .then(Commands.literal("local").requires(FrierenCommands::canManageAi)
                                .then(Commands.argument("until", StringArgumentType.word()).executes(c -> pause(c, StringArgumentType.getString(c, "until")))))
                        .then(Commands.literal("resume").requires(FrierenCommands::canManageAi)
                                .executes(c -> pause(c, null))))
                .then(Commands.literal("chest").executes(FrierenCommands::chest))
                .then(Commands.literal("count")
                        .executes(FrierenCommands::count))
                .then(Commands.literal("mana")
                        .executes(FrierenCommands::manaGet)
                        .then(Commands.literal("get").executes(FrierenCommands::manaGet))
                        .then(Commands.literal("fill").executes(FrierenCommands::manaFill))
                        .then(Commands.literal("set")
                                .then(Commands.argument("value", DoubleArgumentType.doubleArg(0.0, 100000.0))
                                        .executes(ctx -> manaSet(ctx, DoubleArgumentType.getDouble(ctx, "value")))))
                        .then(Commands.literal("add")
                                .then(Commands.argument("value", DoubleArgumentType.doubleArg(-100000.0, 100000.0))
                                        .executes(ctx -> manaAdd(ctx, DoubleArgumentType.getDouble(ctx, "value")))))
                        .then(Commands.literal("max")
                                .then(Commands.argument("value", DoubleArgumentType.doubleArg(1.0, 100000.0))
                                        .executes(ctx -> manaMax(ctx, DoubleArgumentType.getDouble(ctx, "value"))))))
                .then(Commands.literal("zoltraak")
                        .executes(ctx -> zoltraakMode(ctx, null))
                        .then(Commands.literal("single").executes(ctx -> zoltraakMode(ctx, com.mak.frieren.item.Zoltraak.Mode.SINGLE)))
                        .then(Commands.literal("rapid").executes(ctx -> zoltraakMode(ctx, com.mak.frieren.item.Zoltraak.Mode.RAPID)))
                        .then(Commands.literal("great").executes(ctx -> zoltraakMode(ctx, com.mak.frieren.item.Zoltraak.Mode.GREAT)))
                        .then(Commands.literal("mode")
                                .then(Commands.literal("single").executes(ctx -> zoltraakMode(ctx, com.mak.frieren.item.Zoltraak.Mode.SINGLE)))
                                .then(Commands.literal("rapid").executes(ctx -> zoltraakMode(ctx, com.mak.frieren.item.Zoltraak.Mode.RAPID)))
                                .then(Commands.literal("great").executes(ctx -> zoltraakMode(ctx, com.mak.frieren.item.Zoltraak.Mode.GREAT)))))
                .then(Commands.literal("learn")
                        .then(Commands.argument("spell", StringArgumentType.word())
                                .suggests((ctx, builder) -> {
                                    for (String id : com.mak.frieren.item.SpellKnowledge.ownSpells()) {
                                        builder.suggest(id.substring(id.indexOf(':') + 1));
                                    }
                                    builder.suggest("all");
                                    return builder.buildFuture();
                                })
                                .executes(FrierenCommands::learnSpell)))
                .then(poseTestNode())
                .then(outfitNode())
                .then(Commands.literal("staff")
                        .executes(FrierenCommands::staffList)
                        .then(Commands.literal("flowers")
                                .executes(ctx -> selectFlowers(ctx, -1))
                                .then(Commands.argument("level", IntegerArgumentType.integer(1, com.mak.frieren.item.FlowerField.MAX_LEVEL))
                                        .executes(ctx -> selectFlowers(ctx, IntegerArgumentType.getInteger(ctx, "level")))))
                        .then(Commands.literal("mikheit")
                                .executes(FrierenCommands::selectMikheit))
                        .then(Commands.literal("sorganeil")
                                .executes(FrierenCommands::selectSorganeil))
                        .then(Commands.literal("reelseiden")
                                .executes(FrierenCommands::selectReelseiden))
                        .then(Commands.literal("judradjim")
                                .executes(FrierenCommands::selectJudradjim))
                        .then(Commands.literal("vollzanbel")
                                .executes(ctx -> selectVollzanbel(ctx, -1))
                                .then(Commands.argument("level", IntegerArgumentType.integer(1, com.mak.frieren.item.Vollzanbel.MAX_LEVEL))
                                        .executes(ctx -> selectVollzanbel(ctx, IntegerArgumentType.getInteger(ctx, "level")))))
                        .then(Commands.literal("detox")
                                .executes(ctx -> selectDetox(ctx, -1))
                                .then(Commands.argument("level", IntegerArgumentType.integer(1, com.mak.frieren.item.Detox.MAX_LEVEL))
                                        .executes(ctx -> selectDetox(ctx, IntegerArgumentType.getInteger(ctx, "level")))))
                        .then(Commands.literal("diagnosis")
                                .executes(FrierenCommands::selectDiagnosis))
                        .then(Commands.literal("sharp_wire")
                                .executes(ctx -> selectSharpWire(ctx, -1))
                                .then(Commands.argument("level", IntegerArgumentType.integer(1, com.mak.frieren.item.SharpWire.MAX_LEVEL))
                                        .executes(ctx -> selectSharpWire(ctx, IntegerArgumentType.getInteger(ctx, "level")))))
                        .then(Commands.literal("identify_poison")
                                .executes(FrierenCommands::selectIdentifyPoison))
                        .then(Commands.literal("three_spears")
                                .executes(ctx -> selectThreeSpears(ctx, -1))
                                .then(Commands.argument("level", IntegerArgumentType.integer(1, com.mak.frieren.item.ThreeSpears.MAX_LEVEL))
                                        .executes(ctx -> selectThreeSpears(ctx, IntegerArgumentType.getInteger(ctx, "level")))))
                        .then(Commands.literal("nephtyr")
                                .executes(ctx -> selectNephtyr(ctx, -1))
                                .then(Commands.argument("level", IntegerArgumentType.integer(1, com.mak.frieren.item.Nephtyr.MAX_LEVEL))
                                        .executes(ctx -> selectNephtyr(ctx, IntegerArgumentType.getInteger(ctx, "level")))))
                        .then(Commands.literal("defense")
                                .executes(ctx -> selectOwnDefense(ctx, -1))
                                .then(Commands.argument("level", IntegerArgumentType.integer(1, com.mak.frieren.item.Defense.MAX_LEVEL))
                                        .executes(ctx -> selectOwnDefense(ctx, IntegerArgumentType.getInteger(ctx, "level")))))
                        .then(Commands.literal("defense_hex")
                                .executes(ctx -> selectOwnDefense(ctx, -1, StaffSpellConfig.OWN_DEFENSE_HEX, "Защитная магия: хексы"))
                                .then(Commands.argument("level", IntegerArgumentType.integer(1, com.mak.frieren.item.Defense.MAX_LEVEL))
                                        .executes(ctx -> selectOwnDefense(ctx, IntegerArgumentType.getInteger(ctx, "level"), StaffSpellConfig.OWN_DEFENSE_HEX, "Защитная магия: хексы"))))
                        .then(Commands.literal("zoltraak")
                                .executes(ctx -> selectOwnZoltraak(ctx, -1, StaffSpellConfig.OWN_ZOLTRAAK, "Зольтраак (свой)"))
                                .then(Commands.argument("level", IntegerArgumentType.integer(1, com.mak.frieren.item.Zoltraak.MAX_LEVEL))
                                        .executes(ctx -> selectOwnZoltraak(ctx, IntegerArgumentType.getInteger(ctx, "level"), StaffSpellConfig.OWN_ZOLTRAAK, "Зольтраак (свой)"))))
                        .then(Commands.literal("black_zoltraak")
                                .executes(ctx -> selectOwnZoltraak(ctx, -1, StaffSpellConfig.OWN_BLACK_ZOLTRAAK, "Чёрный Зольтраак"))
                                .then(Commands.argument("level", IntegerArgumentType.integer(1, com.mak.frieren.item.Zoltraak.MAX_LEVEL))
                                        .executes(ctx -> selectOwnZoltraak(ctx, IntegerArgumentType.getInteger(ctx, "level"), StaffSpellConfig.OWN_BLACK_ZOLTRAAK, "Чёрный Зольтраак"))))
                        .then(Commands.literal("catastravia")
                                .executes(ctx -> selectCatastravia(ctx, -1))
                                .then(Commands.argument("level", IntegerArgumentType.integer(1, com.mak.frieren.item.Catastravia.MAX_LEVEL))
                                        .executes(ctx -> selectCatastravia(ctx, IntegerArgumentType.getInteger(ctx, "level")))))
                        .then(Commands.literal("reload")
                                .executes(FrierenCommands::staffReload))
                        .then(Commands.literal("next")
                                .executes(FrierenCommands::staffNext))
                        .then(staffFpNode())
                        .then(staffPoseNode())
                        .then(staffArmNode())
                        .then(staffTpNode())
                        .then(staffSetNode())
                        .then(Commands.literal("info")
                                .executes(FrierenCommands::staffInfo))
                        .then(Commands.literal("select")
                                .then(Commands.argument("slot", IntegerArgumentType.integer(1))
                                        .executes(FrierenCommands::staffSelect)))));
    }

    private static int selectFlowers(CommandContext<CommandSourceStack> ctx, int level) throws CommandSyntaxException {
        if (level > 0) StaffSpellConfig.setLevel(StaffSpellConfig.FLOWERS, level);
        var slots = StaffSpellConfig.spells();
        for (int i = 0; i < slots.size(); i++) {
            if (StaffSpellConfig.FLOWERS.equals(slots.get(i).id())) {
                StaffSpellConfig.select(ctx.getSource().getPlayerOrException(), i);
                int lv = slots.get(i).level();
                int radius = com.mak.frieren.item.FlowerField.radius(lv);
                ctx.getSource().sendSuccess(() -> Component.literal("Цветочное поле · уровень " + lv
                        + " · радиус " + radius + " блоков · ПКМ с посохом"), false);
                return 1;
            }
        }
        return 0;
    }

    private static int selectMikheit(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        var slots = StaffSpellConfig.spells();
        for (int i = 0; i < slots.size(); i++) {
            if (StaffSpellConfig.MIKHEIT.equals(slots.get(i).id())) {
                StaffSpellConfig.select(ctx.getSource().getPlayerOrException(), i);
                ctx.getSource().sendSuccess(() -> Component.literal(
                        "Микхайт · ПКМ с посохом по сундуку или мимику в пределах 5 блоков"), false);
                return 1;
            }
        }
        return 0;
    }

    private static int selectSorganeil(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        var slots = StaffSpellConfig.spells();
        for (int i = 0; i < slots.size(); i++) {
            if (StaffSpellConfig.SORGANEIL.equals(slots.get(i).id())) {
                StaffSpellConfig.select(ctx.getSource().getPlayerOrException(), i);
                ctx.getSource().sendSuccess(() -> Component.literal(
                        "Сорганель · ПКМ с посохом по цели, пока она целиком в поле зрения"), false);
                return 1;
            }
        }
        return 0;
    }

    private static int selectReelseiden(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        var slots = StaffSpellConfig.spells();
        for (int i = 0; i < slots.size(); i++) {
            if (StaffSpellConfig.REELSEIDEN.equals(slots.get(i).id())) {
                StaffSpellConfig.select(ctx.getSource().getPlayerOrException(), i);
                ctx.getSource().sendSuccess(() -> Component.literal(
                        "Рейльзайден · ПКМ с посохом — разрез по линии взгляда"), false);
                return 1;
            }
        }
        return 0;
    }

    private static int selectJudradjim(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        var slots = StaffSpellConfig.spells();
        for (int i = 0; i < slots.size(); i++) {
            if (StaffSpellConfig.JUDRAJIM.equals(slots.get(i).id())) {
                StaffSpellConfig.select(ctx.getSource().getPlayerOrException(), i);
                ctx.getSource().sendSuccess(() -> Component.literal(
                        "Джудраджильм · ПКМ с посохом — веер молний по конусу взгляда"), false);
                return 1;
            }
        }
        return 0;
    }

    private static int selectVollzanbel(CommandContext<CommandSourceStack> ctx, int level) throws CommandSyntaxException {
        if (level > 0) StaffSpellConfig.setLevel(StaffSpellConfig.VOLLZANBEL, level);
        var slots = StaffSpellConfig.spells();
        for (int i = 0; i < slots.size(); i++) {
            if (StaffSpellConfig.VOLLZANBEL.equals(slots.get(i).id())) {
                StaffSpellConfig.select(ctx.getSource().getPlayerOrException(), i);
                int lv = com.mak.frieren.item.Vollzanbel.clampLevel(slots.get(i).level());
                ctx.getSource().sendSuccess(() -> Component.literal("Фольцанбель · уровень " + lv
                        + " · радиус " + String.format(java.util.Locale.ROOT, "%.1f", com.mak.frieren.item.Vollzanbel.spreadH(lv)) + " бл."
                        + " · дальность " + String.format(java.util.Locale.ROOT, "%.1f", com.mak.frieren.item.Vollzanbel.reach(lv)) + " бл."
                        + " · урон " + (int) com.mak.frieren.item.Vollzanbel.damage(lv)
                        + " · горение " + com.mak.frieren.item.Vollzanbel.burnSeconds(lv) + " с"
                        + " · ПКМ с посохом"), false);
                return 1;
            }
        }
        return 0;
    }

    private static int selectDetox(CommandContext<CommandSourceStack> ctx, int level) throws CommandSyntaxException {
        if (level > 0) StaffSpellConfig.setLevel(StaffSpellConfig.DETOX, level);
        var slots = StaffSpellConfig.spells();
        for (int i = 0; i < slots.size(); i++) {
            if (StaffSpellConfig.DETOX.equals(slots.get(i).id())) {
                StaffSpellConfig.select(ctx.getSource().getPlayerOrException(), i);
                int lv = com.mak.frieren.item.Detox.clampLevel(slots.get(i).level());
                ctx.getSource().sendSuccess(() -> Component.literal("Детоксикация · уровень " + lv
                        + " · мана " + (int) com.mak.frieren.item.Detox.mana(lv)
                        + " · КД " + com.mak.frieren.item.Detox.cooldownSeconds(lv) + " с"
                        + " · " + (lv == 1 ? "только себя" : lv == 2 ? "себя и союзника по взгляду до "
                                + String.format(java.util.Locale.ROOT, "%.0f", com.mak.frieren.item.Detox.REACH) + " бл."
                                : "всех союзников в радиусе " + String.format(java.util.Locale.ROOT, "%.0f", com.mak.frieren.item.Detox.GROUP_RADIUS) + " бл.")
                        + " · ПКМ с посохом"), false);
                return 1;
            }
        }
        return 0;
    }

    private static int selectDiagnosis(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        var slots = StaffSpellConfig.spells();
        for (int i = 0; i < slots.size(); i++) {
            if (StaffSpellConfig.DIAGNOSIS.equals(slots.get(i).id())) {
                StaffSpellConfig.select(ctx.getSource().getPlayerOrException(), i);
                ctx.getSource().sendSuccess(() -> Component.literal("Определение болезни · мана "
                        + (int) com.mak.frieren.item.Diagnosis.MANA
                        + " · КД " + com.mak.frieren.item.Diagnosis.COOLDOWN_TICKS / 20 + " с"
                        + " · дальность " + String.format(java.util.Locale.ROOT, "%.0f", com.mak.frieren.item.Diagnosis.RANGE) + " бл."
                        + " · ПКМ с посохом"), false);
                return 1;
            }
        }
        return 0;
    }

    private static String manaNumber(double value) {
        return Math.abs(value - Math.rint(value)) < 0.05
                ? String.format(java.util.Locale.ROOT, "%.0f", value)
                : String.format(java.util.Locale.ROOT, "%.1f", value);
    }

    private static int manaGet(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        ctx.getSource().sendSuccess(() -> Component.translatable("frieren.mana.value",
                manaNumber(com.mak.frieren.mana.FrierenMana.current(player)),
                manaNumber(com.mak.frieren.mana.FrierenMana.max(player))), false);
        return 1;
    }

    private static int manaFill(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        com.mak.frieren.mana.FrierenMana.fill(player);
        ctx.getSource().sendSuccess(() -> Component.translatable("frieren.mana.fill",
                manaNumber(com.mak.frieren.mana.FrierenMana.current(player)),
                manaNumber(com.mak.frieren.mana.FrierenMana.max(player))), false);
        return 1;
    }

    private static int manaSet(CommandContext<CommandSourceStack> ctx, double value) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        com.mak.frieren.mana.FrierenMana.set(player, value);
        ctx.getSource().sendSuccess(() -> Component.translatable("frieren.mana.set",
                manaNumber(com.mak.frieren.mana.FrierenMana.current(player)),
                manaNumber(com.mak.frieren.mana.FrierenMana.max(player))), false);
        return 1;
    }

    private static int manaAdd(CommandContext<CommandSourceStack> ctx, double delta) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        com.mak.frieren.mana.FrierenMana.add(player, delta);
        ctx.getSource().sendSuccess(() -> Component.translatable("frieren.mana.add",
                manaNumber(com.mak.frieren.mana.FrierenMana.current(player)),
                manaNumber(com.mak.frieren.mana.FrierenMana.max(player))), false);
        return 1;
    }

    private static int manaMax(CommandContext<CommandSourceStack> ctx, double value) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        com.mak.frieren.mana.FrierenMana.setMax(player, value);
        ctx.getSource().sendSuccess(() -> Component.translatable("frieren.mana.max",
                manaNumber(com.mak.frieren.mana.FrierenMana.max(player))), false);
        return 1;
    }

    /** /frieren zoltraak [single|rapid|great]: shows or picks Zoltraak's cast method for the staff. */
    private static int zoltraakMode(CommandContext<CommandSourceStack> ctx, com.mak.frieren.item.Zoltraak.Mode mode) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        com.mak.frieren.item.Zoltraak.Mode current = mode == null
                ? com.mak.frieren.item.Zoltraak.mode(player)
                : com.mak.frieren.item.Zoltraak.setMode(player, mode);
        Component label = Component.translatable("frieren.zoltraak.mode." + current.name().toLowerCase(java.util.Locale.ROOT));
        ctx.getSource().sendSuccess(() -> Component.translatable("frieren.zoltraak.mode", label), false);
        return 1;
    }

    /** /frieren learn <spell|all>: studies the spell(s) as if the scroll had been studied. */
    private static int learnSpell(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        String raw = StringArgumentType.getString(ctx, "spell");
        if ("all".equalsIgnoreCase(raw)) {
            int added = com.mak.frieren.item.SpellKnowledge.learnAll(player);
            ctx.getSource().sendSuccess(() -> Component.literal("Изучено заклинаний: " + added), false);
            return added > 0 ? 1 : 0;
        }
        String id = raw.contains(":") ? raw : "frieren:" + raw;
        if (!com.mak.frieren.item.SpellKnowledge.isOwnSpell(id)) {
            ctx.getSource().sendFailure(Component.literal("Неизвестное заклинание: " + raw));
            return 0;
        }
        boolean added = com.mak.frieren.item.SpellKnowledge.learn(player, id);
        Component name = Component.translatable(com.mak.frieren.item.SpellKnowledge.nameKey(id));
        ctx.getSource().sendSuccess(() -> added
                ? Component.translatable("frieren.spell.learned", name)
                : Component.translatable("frieren.spell.already_learned", name), false);
        return added ? 1 : 0;
    }

    private static int selectSharpWire(CommandContext<CommandSourceStack> ctx, int level) throws CommandSyntaxException {
        if (level > 0) StaffSpellConfig.setLevel(StaffSpellConfig.SHARP_WIRE, level);
        var slots = StaffSpellConfig.spells();
        for (int i = 0; i < slots.size(); i++) {
            if (StaffSpellConfig.SHARP_WIRE.equals(slots.get(i).id())) {
                StaffSpellConfig.select(ctx.getSource().getPlayerOrException(), i);
                int lv = com.mak.frieren.item.SharpWire.clampLevel(slots.get(i).level());
                ctx.getSource().sendSuccess(() -> Component.literal("Острая проволока · уровень " + lv
                        + " · дальность " + String.format(java.util.Locale.ROOT, "%.0f", com.mak.frieren.item.SharpWire.reach(lv)) + " бл."
                        + " · удержание " + com.mak.frieren.item.SharpWire.durationSeconds(lv) + " с"
                        + " · подъём " + String.format(java.util.Locale.ROOT, "%.1f", com.mak.frieren.item.SharpWire.lift(lv)) + " бл."
                        + " · урон " + String.format(java.util.Locale.ROOT, "%.0f", com.mak.frieren.item.SharpWire.totalDamage(lv))
                        + " · ПКМ с посохом"), false);
                return 1;
            }
        }
        return 0;
    }

    private static int selectIdentifyPoison(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        var slots = StaffSpellConfig.spells();
        for (int i = 0; i < slots.size(); i++) {
            if (StaffSpellConfig.IDENTIFY_POISON.equals(slots.get(i).id())) {
                StaffSpellConfig.select(ctx.getSource().getPlayerOrException(), i);
                ctx.getSource().sendSuccess(() -> Component.literal("Определение яда · мана "
                        + (int) com.mak.frieren.item.IdentifyPoison.MANA
                        + " · КД " + com.mak.frieren.item.IdentifyPoison.COOLDOWN_TICKS / 20 + " с"
                        + " · дальность " + String.format(java.util.Locale.ROOT, "%.0f", com.mak.frieren.item.IdentifyPoison.RANGE) + " бл."
                        + " · ПКМ с посохом"), false);
                return 1;
            }
        }
        return 0;
    }

    private static int selectThreeSpears(CommandContext<CommandSourceStack> ctx, int level) throws CommandSyntaxException {
        if (level > 0) StaffSpellConfig.setLevel(StaffSpellConfig.THREE_SPEARS, level);
        var slots = StaffSpellConfig.spells();
        for (int i = 0; i < slots.size(); i++) {
            if (StaffSpellConfig.THREE_SPEARS.equals(slots.get(i).id())) {
                StaffSpellConfig.select(ctx.getSource().getPlayerOrException(), i);
                int lv = com.mak.frieren.item.ThreeSpears.clampLevel(slots.get(i).level());
                ctx.getSource().sendSuccess(() -> Component.literal("Три копья Богини · уровень " + lv
                        + " · дальность " + String.format(java.util.Locale.ROOT, "%.0f", com.mak.frieren.item.ThreeSpears.reach(lv)) + " бл."
                        + " · урон " + String.format(java.util.Locale.ROOT, "%.0f", com.mak.frieren.item.ThreeSpears.damagePerSpear(lv))
                        + "×3 = " + String.format(java.util.Locale.ROOT, "%.0f", com.mak.frieren.item.ThreeSpears.totalDamage(lv))
                        + " · мана " + (int) com.mak.frieren.item.ThreeSpears.mana(lv)
                        + " · КД " + com.mak.frieren.item.ThreeSpears.cooldownSeconds(lv) + " с"
                        + " · ПКМ с посохом"), false);
                return 1;
            }
        }
        return 0;
    }

    private static int selectNephtyr(CommandContext<CommandSourceStack> ctx, int level) throws CommandSyntaxException {
        if (level > 0) StaffSpellConfig.setLevel(StaffSpellConfig.NEPHTYR, level);
        var slots = StaffSpellConfig.spells();
        for (int i = 0; i < slots.size(); i++) {
            if (StaffSpellConfig.NEPHTYR.equals(slots.get(i).id())) {
                StaffSpellConfig.select(ctx.getSource().getPlayerOrException(), i);
                int lv = com.mak.frieren.item.Nephtyr.clampLevel(slots.get(i).level());
                ctx.getSource().sendSuccess(() -> Component.literal("Нефтир — ледяные стрелы · уровень " + lv
                        + " · дальность " + String.format(java.util.Locale.ROOT, "%.0f", com.mak.frieren.item.Nephtyr.reach(lv)) + " бл."
                        + " · урон " + String.format(java.util.Locale.ROOT, "%.0f", com.mak.frieren.item.Nephtyr.damagePerBlade(lv))
                        + "×" + com.mak.frieren.item.Nephtyr.BLADE_COUNT + " = "
                        + String.format(java.util.Locale.ROOT, "%.0f", com.mak.frieren.item.Nephtyr.totalDamage(lv))
                        + " · охлаждение " + com.mak.frieren.item.Nephtyr.chillSeconds(lv) + " с"
                        + " · мана " + (int) com.mak.frieren.item.Nephtyr.mana(lv)
                        + " · КД " + com.mak.frieren.item.Nephtyr.cooldownSeconds(lv) + " с"
                        + " · ПКМ с посохом"), false);
                return 1;
            }
        }
        return 0;
    }

    private static int selectOwnZoltraak(CommandContext<CommandSourceStack> ctx, int level, String id, String label) throws CommandSyntaxException {
        if (level > 0) StaffSpellConfig.setLevel(id, level);
        var slots = StaffSpellConfig.spells();
        for (int i = 0; i < slots.size(); i++) {
            if (id.equals(slots.get(i).id())) {
                StaffSpellConfig.select(ctx.getSource().getPlayerOrException(), i);
                int lv = com.mak.frieren.item.Zoltraak.clampLevel(slots.get(i).level());
                ctx.getSource().sendSuccess(() -> Component.literal(label + " · уровень " + lv
                        + " · кругов " + com.mak.frieren.item.Zoltraak.beams(lv)
                        + " · урон " + String.format(java.util.Locale.ROOT, "%.0f", com.mak.frieren.item.Zoltraak.damage(lv))
                        + "×" + com.mak.frieren.item.Zoltraak.beams(lv) + " = "
                        + String.format(java.util.Locale.ROOT, "%.0f", com.mak.frieren.item.Zoltraak.totalDamage(lv))
                        + " · дальность " + String.format(java.util.Locale.ROOT, "%.0f", com.mak.frieren.item.Zoltraak.reach(lv)) + " бл."
                        + " · мана " + (int) com.mak.frieren.item.Zoltraak.mana(lv)
                        + " · КД " + com.mak.frieren.item.Zoltraak.cooldownSeconds(lv) + " с"
                        + " · ПКМ с посохом"), false);
                return 1;
            }
        }
        return 0;
    }

    private static int selectOwnDefense(CommandContext<CommandSourceStack> ctx, int level) throws CommandSyntaxException {
        return selectOwnDefense(ctx, level, StaffSpellConfig.OWN_DEFENSE, "Защитная магия");
    }

    private static int selectOwnDefense(CommandContext<CommandSourceStack> ctx, int level, String id, String label) throws CommandSyntaxException {
        if (level > 0) StaffSpellConfig.setLevel(id, level);
        var slots = StaffSpellConfig.spells();
        for (int i = 0; i < slots.size(); i++) {
            if (id.equals(slots.get(i).id())) {
                StaffSpellConfig.select(ctx.getSource().getPlayerOrException(), i);
                int lv = com.mak.frieren.item.Defense.clampLevel(slots.get(i).level());
                ctx.getSource().sendSuccess(() -> Component.literal(label + " · уровень " + lv
                        + " · прочность " + String.format(java.util.Locale.ROOT, "%.0f", com.mak.frieren.item.Defense.capacity(lv))
                        + " · удержание " + com.mak.frieren.item.Defense.durationSeconds(lv) + " с"
                        + " · мана " + (int) com.mak.frieren.item.Defense.mana(lv)
                        + " · КД " + com.mak.frieren.item.Defense.cooldownSeconds(lv) + " с"
                        + " · ПКМ с посохом"), false);
                return 1;
            }
        }
        return 0;
    }

    private static int selectCatastravia(CommandContext<CommandSourceStack> ctx, int level) throws CommandSyntaxException {
        if (level > 0) StaffSpellConfig.setLevel(StaffSpellConfig.CATASTRAVIA, level);
        var slots = StaffSpellConfig.spells();
        for (int i = 0; i < slots.size(); i++) {
            if (StaffSpellConfig.CATASTRAVIA.equals(slots.get(i).id())) {
                StaffSpellConfig.select(ctx.getSource().getPlayerOrException(), i);
                int lv = com.mak.frieren.item.Catastravia.clampLevel(slots.get(i).level());
                ctx.getSource().sendSuccess(() -> Component.literal("Катастровия — светы правосудия · уровень " + lv
                        + " · дальность " + String.format(java.util.Locale.ROOT, "%.0f", com.mak.frieren.item.Catastravia.reach(lv)) + " бл."
                        + " · урон " + String.format(java.util.Locale.ROOT, "%.0f", com.mak.frieren.item.Catastravia.damage(lv))
                        + "×" + com.mak.frieren.item.Catastravia.arrows(lv) + " = "
                        + String.format(java.util.Locale.ROOT, "%.0f", com.mak.frieren.item.Catastravia.totalDamage(lv))
                        + " · взрыв " + String.format(java.util.Locale.ROOT, "%.1f", com.mak.frieren.item.Catastravia.radius(lv)) + " бл."
                        + " · мана " + (int) com.mak.frieren.item.Catastravia.mana(lv)
                        + " · КД " + com.mak.frieren.item.Catastravia.cooldownSeconds(lv) + " с"
                        + " · ПКМ с посохом"), false);
                return 1;
            }
        }
        return 0;
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> outfitNode() {
        var node = Commands.literal("outfit").executes(ctx -> {
            var f = nearby(ctx.getSource().getPlayerOrException());
            var season = f == null ? null : Outfit.currentSeason(f.level());
            if (f != null) {
                String mode = !f.seasonalOutfit() ? "вручную" : season == null ? "сезон недоступен" : "авто · " + season.label;
                ctx.getSource().sendSuccess(() -> Component.literal("Сейчас: " + outfitName(f.outfit()) + " · " + mode), false);
            }
            ctx.getSource().sendSuccess(() -> Component.literal("/frieren outfit spring | summer | autumn | winter | custom | auto"), false);
            return 1;
        });
        for (String mode : java.util.List.of("spring","summer","autumn","winter","original","travel","custom","auto")) {
            boolean auto = mode.equals("auto");
            Outfit choice = switch (mode) {
                case "travel", "original" -> Outfit.TRAVEL;
                case "custom", "auto" -> Outfit.CUSTOM;
                default -> Outfit.Season.valueOf(mode.toUpperCase(java.util.Locale.ROOT)).clothes;
            };
            node.then(Commands.literal(mode).executes(ctx -> {
                var f = nearby(ctx.getSource().getPlayerOrException());
                if (f==null) {
                    ctx.getSource().sendFailure(Component.translatable("frieren.command.no_companion"));
                    return 0;
                }
                if (!f.chooseOutfit(choice,auto)) {
                    String message = auto && Outfit.currentSeason(f.level()) == null
                            ? "Для auto нужен Serene Seasons в Верхнем мире." : "Дождись конца смены наряда.";
                    ctx.getSource().sendFailure(Component.literal(message));
                    return 0;
                }
                ctx.getSource().sendSuccess(() -> Component.literal(auto ? "Фрирен снова выбирает одежду по сезону."
                        : "Выбран образ: " + outfitName(choice) + ". Вернуть смену по сезону: /frieren outfit auto"),false);
                return 1;
            }));
        }
        return node;
    }

    private static String outfitName(Outfit outfit) {
        return switch (outfit) {
            case TRAVEL -> "оригинальный наряд";
            case SUMMER -> "летнее платье";
            case WINTER -> "пальто с шарфом";
            case CUSTOM -> "пользовательский скин";
        };
    }

    /**
     * /frieren pose <name> — force one of her visual states without waiting for
     * combat, low HP or flight. OFF gives control back to the AI.
     */
    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> poseTestNode() {
        com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> node =
                Commands.literal("pose").executes(FrierenCommands::poseList);
        for (FrierenEntity.TestPose pose : FrierenEntity.TestPose.values()) {
            node.then(Commands.literal(pose.name().toLowerCase(java.util.Locale.ROOT))
                    .executes(ctx -> poseTest(ctx, pose)));
        }
        return node;
    }

    private static int poseList(CommandContext<CommandSourceStack> ctx) {
        ctx.getSource().sendSuccess(() -> Component.literal(
                "Позы Фрирен: /frieren pose <"
                        + java.util.Arrays.stream(FrierenEntity.TestPose.values())
                        .map(p -> p.name().toLowerCase(java.util.Locale.ROOT))
                        .collect(java.util.stream.Collectors.joining("|"))
                        + ">. off = обычное AI-состояние."), false);
        return 1;
    }

    private static int poseTest(CommandContext<CommandSourceStack> ctx,
                                FrierenEntity.TestPose pose) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        FrierenEntity frieren = nearby(player);
        if (frieren == null) {
            ctx.getSource().sendFailure(Component.translatable("frieren.command.no_companion"));
            return 0;
        }
        frieren.setTestPose(pose);
        ctx.getSource().sendSuccess(() -> Component.literal(
                "Поза Фрирен: " + pose.name().toLowerCase(java.util.Locale.ROOT)), false);
        return 1;
    }

    /** /frieren staff fp scale x y z rotX rotY rotZ — live tuning, saved to the config. */
    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> staffFpNode() {
        return Commands.literal("fp")
                .requires(FrierenCommands::hasLocalRenderer)
                .then(Commands.argument("scale", FloatArgumentType.floatArg(0.05F, 4.0F))
                        .then(Commands.argument("x", FloatArgumentType.floatArg(-3.0F, 3.0F))
                                .then(Commands.argument("y", FloatArgumentType.floatArg(-3.0F, 3.0F))
                                        .then(Commands.argument("z", FloatArgumentType.floatArg(-3.0F, 3.0F))
                                                .then(Commands.argument("rotX", FloatArgumentType.floatArg(-180.0F, 180.0F))
                                                        .then(Commands.argument("rotY", FloatArgumentType.floatArg(-180.0F, 180.0F))
                                                                .then(Commands.argument("rotZ", FloatArgumentType.floatArg(-180.0F, 180.0F))
                                                                        .executes(FrierenCommands::staffFp))))))));
    }

    /**
     * /frieren staff pose armPitch gripY staffRotX — live tuning of the held pose.
     * The three knobs that decide how the first-person staff lies in the hand.
     */
    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> staffPoseNode() {
        return Commands.literal("pose")
                .requires(FrierenCommands::hasLocalRenderer)
                .then(Commands.argument("armPitch", FloatArgumentType.floatArg(-90.0F, 90.0F))
                        .then(Commands.argument("gripY", FloatArgumentType.floatArg(-2.0F, 2.0F))
                                .then(Commands.argument("staffRotX", FloatArgumentType.floatArg(-180.0F, 180.0F))
                                        .executes(FrierenCommands::staffPose))));
    }

    /**
     * /frieren staff arm twist pitch — rotate the first-person arm. Twist is around
     * the arm's own long axis (local Y, i.e. yRot); pitch tips it up or down.
     */
    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> staffArmNode() {
        return Commands.literal("arm")
                .requires(FrierenCommands::hasLocalRenderer)
                .then(Commands.argument("twist", FloatArgumentType.floatArg(-180.0F, 180.0F))
                        .then(Commands.argument("pitch", FloatArgumentType.floatArg(-90.0F, 90.0F))
                                .executes(FrierenCommands::staffArm)));
    }

    private static int staffArm(CommandContext<CommandSourceStack> ctx) {
        com.mak.frieren.client.StaffRenderConfig.load();

        float twist = FloatArgumentType.getFloat(ctx, "twist");
        float pitch = FloatArgumentType.getFloat(ctx, "pitch");

        com.mak.frieren.client.StaffRenderConfig.fpArmTwist = twist;
        com.mak.frieren.client.StaffRenderConfig.fpArmPitch = pitch;
        com.mak.frieren.client.StaffRenderConfig.save();

        ctx.getSource().sendSuccess(() -> Component.literal(
                "Рука от 1 лица: поворот вокруг оси=" + twist + "° наклон=" + pitch + "°"), false);
        return 1;
    }

    private static int staffPose(CommandContext<CommandSourceStack> ctx) {
        com.mak.frieren.client.StaffRenderConfig.load();

        float pitch = FloatArgumentType.getFloat(ctx, "armPitch");
        float gripY = FloatArgumentType.getFloat(ctx, "gripY");
        float rotX = FloatArgumentType.getFloat(ctx, "staffRotX");

        com.mak.frieren.client.StaffRenderConfig.fpArmPitch = pitch;
        com.mak.frieren.client.StaffRenderConfig.fpGripY = gripY;
        com.mak.frieren.client.StaffRenderConfig.fpStaffRotX = rotX;
        com.mak.frieren.client.StaffRenderConfig.save();

        ctx.getSource().sendSuccess(() -> Component.literal(
                "Поза от 1 лица: наклон руки=" + pitch + "° хват=" + gripY
                        + " наклон посоха=" + rotX + "°"), false);
        return 1;
    }

    /**
     * /frieren staff set <name> <value> — change exactly ONE knob.
     *
     * The bundled commands need every value retyped, which makes it easy to
     * overwrite a good value while adjusting one neighbour. This form loads the
     * saved state, writes one field, and saves the rest untouched, so every knob
     is independent. Names are suggested in chat.
     */
    private static final String[] STAFF_KEYS = {
            "catchCurve", "catchWindup", "catchGripLag",
            "armX", "armXCast", "armY", "armZ", "armPitch", "rightAim", "armTwist",
            "leftHand", "leftX", "leftY", "leftZ",
            "stowX", "stowY", "stowZ", "leftShaft", "staffAim",
            "castRise", "castHold", "castFall",
            "leftRestPitch", "leftRestYaw", "leftRestTwist",
            "leftCastPitch", "leftCastYaw", "leftCastTwist",
            "gripX", "gripY", "gripZ",
            "staffRotX", "staffRotY", "staffRotZ",
            "staffRestRotX", "staffRestRotY", "staffRestRotZ", "scale",
            "tpX", "tpY", "tpZ", "tpLeftShaft", "tpTorsoYaw", "sceneX", "restTilt"
    };

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> staffSetNode() {
        return Commands.literal("set")
                .requires(FrierenCommands::hasLocalRenderer)
                .then(Commands.argument("name", StringArgumentType.word())
                        .suggests((ctx, builder) -> {
                            for (String key : STAFF_KEYS) builder.suggest(key);
                            return builder.buildFuture();
                        })
                        .then(Commands.argument("value", FloatArgumentType.floatArg(-360.0F, 360.0F))
                                .executes(FrierenCommands::staffSet)));
    }

    private static int staffSet(CommandContext<CommandSourceStack> ctx) {
        com.mak.frieren.client.StaffRenderConfig.load();

        String name = StringArgumentType.getString(ctx, "name");
        float value = FloatArgumentType.getFloat(ctx, "value");

        switch (name.toLowerCase(java.util.Locale.ROOT)) {
            case "catchcurve" -> com.mak.frieren.client.StaffRenderConfig.catchCurve = value > 0.5F;
            case "catchwindup" -> com.mak.frieren.client.StaffRenderConfig.catchWindup = value;
            case "catchgriplag" -> com.mak.frieren.client.StaffRenderConfig.catchGripLag = value;
            case "armx" -> com.mak.frieren.client.StaffRenderConfig.fpArmX = value;
            case "armxcast" -> com.mak.frieren.client.StaffRenderConfig.fpArmXCast = value;
            case "army" -> com.mak.frieren.client.StaffRenderConfig.fpArmY = value;
            case "armz" -> com.mak.frieren.client.StaffRenderConfig.fpArmZ = value;
            case "armpitch" -> com.mak.frieren.client.StaffRenderConfig.fpArmPitch = value;
            case "rightaim" -> com.mak.frieren.client.StaffRenderConfig.fpRightAim = value;
            case "armtwist" -> com.mak.frieren.client.StaffRenderConfig.fpArmTwist = value;
            case "lefthand" -> com.mak.frieren.client.StaffRenderConfig.fpLeftHand = value > 0.5F;
            case "leftx" -> com.mak.frieren.client.StaffRenderConfig.fpLeftX = value;
            case "lefty" -> com.mak.frieren.client.StaffRenderConfig.fpLeftY = value;
            case "leftz" -> com.mak.frieren.client.StaffRenderConfig.fpLeftZ = value;
            case "stowx" -> com.mak.frieren.client.StaffRenderConfig.fpLeftStowX = value;
            case "stowy" -> com.mak.frieren.client.StaffRenderConfig.fpLeftStowY = value;
            case "stowz" -> com.mak.frieren.client.StaffRenderConfig.fpLeftStowZ = value;
            case "leftshaft" -> com.mak.frieren.client.StaffRenderConfig.fpLeftShaft = value;
            case "staffaim" -> com.mak.frieren.client.StaffRenderConfig.fpStaffAim = value;
            case "castrise" -> com.mak.frieren.client.StaffRenderConfig.castRise = (int) value;
            case "casthold" -> com.mak.frieren.client.StaffRenderConfig.castHold = (int) value;
            case "castfall" -> com.mak.frieren.client.StaffRenderConfig.castFall = (int) value;
            case "leftrestpitch" -> com.mak.frieren.client.StaffRenderConfig.fpLeftRestPitch = value;
            case "leftrestyaw" -> com.mak.frieren.client.StaffRenderConfig.fpLeftRestYaw = value;
            case "leftresttwist" -> com.mak.frieren.client.StaffRenderConfig.fpLeftRestTwist = value;
            case "leftcastpitch" -> com.mak.frieren.client.StaffRenderConfig.fpLeftCastPitch = value;
            case "leftcastyaw" -> com.mak.frieren.client.StaffRenderConfig.fpLeftCastYaw = value;
            case "leftcasttwist" -> com.mak.frieren.client.StaffRenderConfig.fpLeftCastTwist = value;
            case "gripx" -> com.mak.frieren.client.StaffRenderConfig.fpGripX = value;
            case "gripy" -> com.mak.frieren.client.StaffRenderConfig.fpGripY = value;
            case "gripz" -> com.mak.frieren.client.StaffRenderConfig.fpGripZ = value;
            case "staffrotx" -> com.mak.frieren.client.StaffRenderConfig.fpStaffRotX = value;
            case "staffroty" -> com.mak.frieren.client.StaffRenderConfig.fpStaffRotY = value;
            case "staffrotz" -> com.mak.frieren.client.StaffRenderConfig.fpStaffRotZ = value;
            case "staffrestrotx" -> com.mak.frieren.client.StaffRenderConfig.fpStaffRestRotX = value;
            case "staffrestroty" -> com.mak.frieren.client.StaffRenderConfig.fpStaffRestRotY = value;
            case "staffrestrotz" -> com.mak.frieren.client.StaffRenderConfig.fpStaffRestRotZ = value;
            case "scale" -> com.mak.frieren.client.StaffRenderConfig.fpScale = value;
            case "tpx" -> com.mak.frieren.client.StaffRenderConfig.PLAYER.tpX = value;
            case "tpy" -> com.mak.frieren.client.StaffRenderConfig.PLAYER.tpY = value;
            case "tpz" -> com.mak.frieren.client.StaffRenderConfig.PLAYER.tpZ = value;
            case "tpshaft", "tpleftshaft" -> com.mak.frieren.client.StaffRenderConfig.tpLeftShaft = value;
            case "tptorso", "tptorsoyaw" -> com.mak.frieren.client.StaffRenderConfig.tpTorsoYaw = value;
            case "scenex" -> com.mak.frieren.client.StaffRenderConfig.fpSceneX = value;
            case "resttilt" -> com.mak.frieren.client.StaffRenderConfig.PLAYER.restTilt = value;
            default -> {
                ctx.getSource().sendFailure(Component.literal(
                        "Нет такого значения: " + name + ". Доступные: "
                                + String.join(", ", STAFF_KEYS)));
                return 0;
            }
        }

        com.mak.frieren.client.StaffRenderConfig.save();
        ctx.getSource().sendSuccess(() -> Component.literal(name + " = " + value), false);
        return 1;
    }

    private static int talk(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        FrierenEntity frieren = nearby(player);

        if (frieren == null) {
            ctx.getSource().sendFailure(Component.translatable("frieren.command.no_companion"));
            return 0;
        }

        frieren.talkAbout(player, StringArgumentType.getString(ctx, "topic"));
        return 1;
    }

    private static int topics(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        FrierenEntity frieren = nearby(player);

        if (frieren == null) {
            ctx.getSource().sendFailure(Component.translatable("frieren.command.no_companion"));
            return 0;
        }

        frieren.openConversation(player);
        return 1;
    }

    private static int reload(CommandContext<CommandSourceStack> ctx) {
        if (hasLocalRenderer(ctx.getSource())) {
            com.mak.frieren.client.StaffRenderConfig.load();
            com.mak.frieren.client.StaffModel.reload();
        }
        StaffSpellConfig.reload();
        FrierenText.reload();
        FrierenAi.reload();
        ctx.getSource().sendSuccess(() -> Component.translatable("frieren.command.reloaded"), false);
        return 1;
    }

    private static int staffList(CommandContext<CommandSourceStack> ctx) {
        StaffSpellConfig.load();
        ctx.getSource().sendSuccess(() -> Component.literal(
                "Заклинания посоха (" + StaffSpellConfig.path() + "):"), false);

        java.util.List<StaffSpellConfig.Slot> slots = StaffSpellConfig.spells();
        for (int i = 0; i < slots.size(); i++) {
            final int index = i;
            final StaffSpellConfig.Slot slot = slots.get(i);
            final String mark = index == StaffSpellConfig.selectedIndex(ctx.getSource().getPlayer()) ? " › " : "   ";
            ctx.getSource().sendSuccess(() -> Component.literal(
                    mark + (index + 1) + ". " + slot.label() + "  [" + slot.id() + "  lvl " + slot.level() + "]"), false);
        }
        return slots.size();
    }

    private static int staffReload(CommandContext<CommandSourceStack> ctx) {
        StaffSpellConfig.reload();
        // Also re-reads config/frieren/staff/staff.json, so a remodelled staff
        // shows up on the next frame instead of needing a new jar.
        if (hasLocalRenderer(ctx.getSource())) com.mak.frieren.client.StaffModel.reload();
        ctx.getSource().sendSuccess(() -> Component.literal(
                "Список заклинаний и модель посоха перезагружены."), false);
        return 1;
    }

    private static int staffNext(CommandContext<CommandSourceStack> ctx) {
        StaffSpellConfig.load();
        StaffSpellConfig.Slot slot = StaffSpellConfig.cycle(ctx.getSource().getPlayer());
        ctx.getSource().sendSuccess(() -> Component.literal(
                slot == null ? "Заклинаний в посохе нет." : "Выбрано: " + slot.label()), false);
        return 1;
    }

    /** /frieren staff tp x y z restTilt — third-person placement, saved to the config. */
    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> staffTpNode() {
        return Commands.literal("tp")
                .requires(FrierenCommands::hasLocalRenderer)
                .then(Commands.argument("x", FloatArgumentType.floatArg(-1.5F, 1.5F))
                        .then(Commands.argument("y", FloatArgumentType.floatArg(-1.5F, 1.5F))
                                .then(Commands.argument("z", FloatArgumentType.floatArg(-1.5F, 1.5F))
                                        .then(Commands.argument("restTilt", FloatArgumentType.floatArg(-180.0F, 180.0F))
                                                .executes(FrierenCommands::staffTp)))));
    }

    private static int staffTp(CommandContext<CommandSourceStack> ctx) {
        com.mak.frieren.client.StaffRenderConfig.load();

        float x = FloatArgumentType.getFloat(ctx, "x");
        float y = FloatArgumentType.getFloat(ctx, "y");
        float z = FloatArgumentType.getFloat(ctx, "z");
        float tilt = FloatArgumentType.getFloat(ctx, "restTilt");

        com.mak.frieren.client.StaffRenderConfig.PLAYER.tpX = x;
        com.mak.frieren.client.StaffRenderConfig.PLAYER.tpY = y;
        com.mak.frieren.client.StaffRenderConfig.PLAYER.tpZ = z;
        com.mak.frieren.client.StaffRenderConfig.PLAYER.restTilt = tilt;
        com.mak.frieren.client.StaffRenderConfig.save();

        ctx.getSource().sendSuccess(() -> Component.literal(
                "Посох, третье лицо: сдвиг=(" + x + ", " + y + ", " + z + ") наклон=" + tilt + "°"), false);
        return 1;
    }

    /**
     * /frieren staff info — the live state of the staff, in one line.
     *
     * Exists so that "the staff twitches" is answered by numbers instead of by
     * guessing which of four matrices is wrong.
     */
    private static int staffInfo(CommandContext<CommandSourceStack> ctx) {
        if (!hasLocalRenderer(ctx.getSource())) {
            ctx.getSource().sendFailure(Component.literal("Диагностика рендера доступна в локальном клиенте."));
            return 0;
        }
        String text = com.mak.frieren.client.StaffItemRenderer.describe()
                + " | " + com.mak.frieren.client.StaffHandFit.diagnostics();
        ctx.getSource().sendSuccess(() -> Component.literal(text), false);
        return 1;
    }

    /**
     * Tunes the first-person staff live: /frieren staff fp scale x y z rotX rotY rotZ.
     * Saved to staff_render.json, so a good view survives a restart.
     */
    private static int staffFp(CommandContext<CommandSourceStack> ctx) {
        com.mak.frieren.client.StaffRenderConfig.load();

        float scale = FloatArgumentType.getFloat(ctx, "scale");
        float x = FloatArgumentType.getFloat(ctx, "x");
        float y = FloatArgumentType.getFloat(ctx, "y");
        float z = FloatArgumentType.getFloat(ctx, "z");
        float rx = FloatArgumentType.getFloat(ctx, "rotX");
        float ry = FloatArgumentType.getFloat(ctx, "rotY");
        float rz = FloatArgumentType.getFloat(ctx, "rotZ");

        com.mak.frieren.client.StaffRenderConfig.fpScale = scale;
        com.mak.frieren.client.StaffRenderConfig.fpX = x;
        com.mak.frieren.client.StaffRenderConfig.fpY = y;
        com.mak.frieren.client.StaffRenderConfig.fpZ = z;
        com.mak.frieren.client.StaffRenderConfig.fpRotX = rx;
        com.mak.frieren.client.StaffRenderConfig.fpRotY = ry;
        com.mak.frieren.client.StaffRenderConfig.fpRotZ = rz;
        com.mak.frieren.client.StaffRenderConfig.save();

        ctx.getSource().sendSuccess(() -> Component.literal(
                "Посох, первое лицо: scale=" + scale + " offset=(" + x + ", " + y + ", " + z
                        + ") rot=(" + rx + ", " + ry + ", " + rz + ")"), false);
        return 1;
    }

    private static int staffSelect(CommandContext<CommandSourceStack> ctx) {
        StaffSpellConfig.load();
        int index = IntegerArgumentType.getInteger(ctx, "slot") - 1;
        ServerPlayer player = ctx.getSource().getPlayer();
        StaffSpellConfig.select(player, index);
        StaffSpellConfig.Slot slot = StaffSpellConfig.current(player);
        ctx.getSource().sendSuccess(() -> Component.literal(
                slot == null ? "Заклинаний в посохе нет." : "Выбрано: " + slot.label()), false);
        return 1;
    }

    private static int count(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        if (player == null) return 0;

        int total = FrierenSpawner.count(player.serverLevel());
        int removed = FrierenSpawner.dedupe(player.serverLevel());

        String text = "Фрирен в мире: " + total + (removed > 0 ? ", убрано дублей: " + removed : "");
        ctx.getSource().sendSuccess(() -> Component.literal(text), false);
        return 1;
    }

    private static int chest(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        var mage = nearby(player);
        if (mage == null) {
            ctx.getSource().sendFailure(Component.translatable("frieren.command.no_companion"));
            return 0;
        }
        return mage.requestChest(player) ? 1 : 0;
    }

    private static boolean canManageAi(CommandSourceStack source) {
        return source.hasPermission(2) || source.getEntity() instanceof ServerPlayer player
                && source.getServer().isSingleplayerOwner(player.getGameProfile());
    }

    private static int pause(CommandContext<CommandSourceStack> ctx, String date) {
        try {
            FrierenAi.pauseUntil(date == null ? null : java.time.LocalDate.parse(date));
            return ai(ctx);
        } catch (java.time.DateTimeException | java.io.IOException e) {
            ctx.getSource().sendFailure(Component.literal("Не удалось сохранить паузу. Нужна будущая дата ГГГГ-ММ-ДД."));
            return 0;
        }
    }

    private static int ai(CommandContext<CommandSourceStack> ctx) {
        FrierenAi.Settings s = FrierenAi.settings();

        String state = !s.enabled ? "Диалоги: локальные. Внешний ИИ выключен."
                : FrierenAi.paused() ? "Диалоги: локальные до " + FrierenAi.until() + " (время сервера)."
                : "ИИ включён. Провайдеров: " + s.chain().size() + (FrierenAi.busy() ? ". Жду ответа." : "");

        ctx.getSource().sendSuccess(() -> Component.literal(state), false);
        ctx.getSource().sendSuccess(() -> Component.literal("Файл настроек: config/frieren/ai.json"), false);

        if (!FrierenAi.paused() && !FrierenAi.lastError().isBlank()) {
            ctx.getSource().sendSuccess(() -> Component.literal("Последняя ошибка: " + FrierenAi.lastError()), false);
        }
        return 1;
    }

    private static FrierenEntity nearby(ServerPlayer player) {
        return player.serverLevel()
                .getEntitiesOfClass(FrierenEntity.class, player.getBoundingBox().inflate(32.0D))
                .stream()
                .filter(f -> player.getUUID().equals(f.ownerUuid()))
                .findFirst()
                .orElse(null);
    }

    private static boolean hasLocalRenderer(CommandSourceStack source) {
        return net.neoforged.fml.loading.FMLEnvironment.dist == net.neoforged.api.distmarker.Dist.CLIENT
                && source.getServer().isSingleplayer();
    }
}
