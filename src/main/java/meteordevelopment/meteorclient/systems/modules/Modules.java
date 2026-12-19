/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.systems.modules;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.datafixers.util.Pair;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ReferenceOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.events.game.GameJoinedEvent;
import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.game.OpenScreenEvent;
import meteordevelopment.meteorclient.events.meteor.ActiveModulesChangedEvent;
import meteordevelopment.meteorclient.events.meteor.KeyInputEvent;
import meteordevelopment.meteorclient.events.meteor.ModuleBindChangedEvent;
import meteordevelopment.meteorclient.events.meteor.MouseClickEvent;
import meteordevelopment.meteorclient.pathing.BaritoneUtils;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.System;
import meteordevelopment.meteorclient.systems.Systems;
import meteordevelopment.meteorclient.systems.config.Config;
import meteordevelopment.meteorclient.systems.modules.combat.*;
import meteordevelopment.meteorclient.systems.modules.misc.*;
import meteordevelopment.meteorclient.systems.modules.misc.swarm.Swarm;
import meteordevelopment.meteorclient.systems.modules.movement.*;
import meteordevelopment.meteorclient.systems.modules.player.*;
import meteordevelopment.meteorclient.systems.modules.render.*;
import meteordevelopment.meteorclient.systems.modules.render.blockesp.BlockESP;
import meteordevelopment.meteorclient.systems.modules.render.marker.Marker;
import meteordevelopment.meteorclient.systems.modules.world.*;
import meteordevelopment.meteorclient.systems.modules.world.Timer;
import meteordevelopment.meteorclient.utils.Utils;
import meteordevelopment.meteorclient.utils.misc.Keybind;
import meteordevelopment.meteorclient.utils.misc.ValueComparableMap;
import meteordevelopment.meteorclient.utils.misc.input.Input;
import meteordevelopment.meteorclient.utils.misc.input.KeyAction;
import meteordevelopment.orbit.EventHandler;
import meteordevelopment.orbit.EventPriority;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.jspecify.annotations.Nullable;

import java.io.File;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

import static meteordevelopment.meteorclient.MeteorClient.mc;

public class Modules extends System<Modules> {
    private static final List<Category> CATEGORIES = new ArrayList<>();

    private final Map<Class<? extends Module>, Module> moduleInstances = new Reference2ReferenceOpenHashMap<>();
    private final Map<Category, List<Module>> groups = new Reference2ReferenceOpenHashMap<>();

    private final Set<Module> active = new ReferenceOpenHashSet<>();
    private @Nullable Module moduleToBind;
    private boolean awaitingKeyRelease = false;
    private boolean deactivating = false;

    public Modules() {
        super("modules");
    }

    public static Modules get() {
        return Systems.get(Modules.class);
    }

    @Override
    public void init() {
        initCombat();
        initPlayer();
        initMovement();
        initRender();
        initWorld();
        initMisc();
        setupMergedModules();
    }

    @Override
    public void load(File folder) {
        for (Module module : getAll()) {
            for (SettingGroup group : module.settings) {
                for (Setting<?> setting : group) setting.reset();
            }
        }

        super.load(folder);
    }

    public void sortModules() {
        for (List<Module> modules : groups.values()) {
            modules.sort(Comparator.comparing(o -> o.title));
        }
    }

    public static void registerCategory(Category category) {
        if (!Categories.REGISTERING)
            throw new RuntimeException("Modules.registerCategory - Cannot register category outside of onRegisterCategories callback.");

        CATEGORIES.add(category);
    }

    public static Iterable<Category> loopCategories() {
        return CATEGORIES;
    }

    @SuppressWarnings("unchecked")
    @Nullable
    public <T extends Module> T get(Class<T> klass) {
        return (T) moduleInstances.get(klass);
    }

    @SuppressWarnings("unused")
    public <T extends Module> Optional<T> getOptional(Class<T> klass) {
        return Optional.ofNullable(get(klass));
    }

    @Nullable
    public Module get(String name) {
        for (Module module : moduleInstances.values()) {
            if (module.name.equalsIgnoreCase(name)) return module;
        }

        return null;
    }

    public boolean isActive(Class<? extends Module> klass) {
        Module module = get(klass);
        return module != null && module.isActive();
    }

    public List<Module> getGroup(Category category) {
        return groups.computeIfAbsent(category, _ -> new ArrayList<>());
    }

    public Collection<Module> getAll() {
        return moduleInstances.values();
    }


    public int getCount() {
        return moduleInstances.size();
    }

    public boolean isDeactivating() {
        return deactivating;
    }

    public Collection<Module> getActive() {
        return active;
    }

    public List<Pair<Module, String>> searchTitles(String text) {
        Object2IntMap<Pair<Module, String>> modules = new Object2IntOpenHashMap<>();

        for (Module module : this.moduleInstances.values()) {
            if (module.hidden) continue;
            String title = module.title;
            int score = Utils.searchLevenshteinDefault(title, text, false);

            if (Config.get().moduleAliases.get()) {
                for (String alias : module.aliases) {
                    int aliasScore = Utils.searchLevenshteinDefault(alias, text, false);
                    if (aliasScore < score) {
                        title = module.title + " (" + alias + ")";
                        score = aliasScore;
                    }
                }
            }

            modules.put(Pair.of(module, title), score);
        }

        List<Pair<Module, String>> l = new ArrayList<>(modules.keySet());
        l.sort(Comparator.comparingInt(modules::getInt));

        return l;
    }

    public Set<Module> searchSettingTitles(String text) {
        Map<Module, Integer> modules = new ValueComparableMap<>(Comparator.naturalOrder());

        for (Module module : this.moduleInstances.values()) {
            if (module.hidden) continue;
            int lowest = Integer.MAX_VALUE;
            for (SettingGroup sg : module.settings) {
                for (Setting<?> setting : sg) {
                    int score = Utils.searchLevenshteinDefault(setting.title, text, false);
                    if (score < lowest) lowest = score;
                }
            }
            modules.put(module, modules.getOrDefault(module, 0) + lowest);
        }

        return modules.keySet();
    }

    // Surface-level merges: child modules keep working internally (mixins and
    // Modules.get(Child.class) calls untouched) but are hidden from the GUI.
    // Each child gets a toggle + its settings inside the parent module.
    private final Map<Module, List<Pair<Module, Setting<Boolean>>>> mergedChildren = new Reference2ReferenceOpenHashMap<>();

    private void setupMergedModules() {
        // ESP: Entities = ESP's own settings; Blocks = BlockESP + StorageESP.
        merge(ESP.class, LightOverlay.class, "Light", "light");
        merge(ESP.class, BlockESP.class, "Blocks", "blocks");
        merge(ESP.class, StorageESP.class, "Blocks", "storage");
        merge(ESP.class, ItemHighlight.class, "Items", "items");
        merge(ESP.class, Chams.class, "Chams", "chams");
        merge(ESP.class, Nametags.class, "Nametags", "nametags");
        merge(ESP.class, WallHack.class, "Wall Hack", "wall-hack");
        merge(Offhand.class, AutoTotem.class, "Auto Totem", "auto-totem");
        merge(AutoMend.class, AutoEXP.class, "Auto EXP", "auto-exp");
        merge(Marker.class, Breadcrumbs.class, "Breadcrumbs", "breadcrumbs");
    }

    private void merge(Class<? extends Module> parentClass, Class<? extends Module> childClass, String section, String toggleName) {
        Module parent = get(parentClass);
        Module child = get(childClass);
        if (parent == null || child == null) return;
        child.hidden = true;

        SettingGroup group = null;
        for (SettingGroup g : parent.settings) {
            if (g.name.equals(section)) { group = g; break; }
        }
        if (group == null) group = parent.settings.createGroup(section);

        Setting<Boolean> toggle = group.add(new BoolSetting.Builder()
            .name(toggleName)
            .description("Enables " + child.title + " while " + parent.title + " is on.")
            .defaultValue(false)
            .onChanged(enabled -> {
                if (parent.isActive()) {
                    if (enabled) child.enable(); else child.disable();
                }
            })
            .build());
        mergedChildren.computeIfAbsent(parent, _ -> new ArrayList<>()).add(Pair.of(child, toggle));

        for (SettingGroup childGroup : child.settings) {
            SettingGroup target = group;
            if (!childGroup.name.equals("General")) {
                String subName = section + " - " + childGroup.name;
                target = null;
                for (SettingGroup g : parent.settings) {
                    if (g.name.equals(subName)) { target = g; break; }
                }
                if (target == null) target = parent.settings.createGroup(subName);
            }
            for (Setting<?> setting : childGroup) target.add(setting);
        }
    }

    /** Called from parent modules' onActivate/onDeactivate. */
    public void syncMergedChildren(Module parent, boolean activating) {
        List<Pair<Module, Setting<Boolean>>> children = mergedChildren.get(parent);
        if (children == null) return;
        for (Pair<Module, Setting<Boolean>> pair : children) {
            if (activating) {
                if (pair.getSecond().get()) pair.getFirst().enable();
            } else {
                pair.getFirst().disable();
            }
        }
    }

    void addActive(Module module) {
        synchronized (active) {
            if (active.add(module)) {
                MeteorClient.EVENT_BUS.post(ActiveModulesChangedEvent.get());
            }
        }
    }

    void removeActive(Module module) {
        synchronized (active) {
            if (active.remove(module)) {
                MeteorClient.EVENT_BUS.post(ActiveModulesChangedEvent.get());
            }
        }
    }

    // Binding

    public void setModuleToBind(@Nullable Module moduleToBind) {
        this.moduleToBind = moduleToBind;
    }

    /***
     * @see meteordevelopment.meteorclient.commands.commands.BindCommand
     * For ensuring we don't instantly bind the module to the enter key.
     */
    public void awaitKeyRelease() {
        this.awaitingKeyRelease = true;
    }

    public boolean isBinding() {
        return moduleToBind != null;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    private void onKeyBinding(KeyInputEvent event) {
        if (event.action == KeyAction.Release && onBinding(true, event.key(), event.modifiers())) event.cancel();
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    private void onButtonBinding(MouseClickEvent event) {
        if (event.action == KeyAction.Release && onBinding(false, event.button(), 0)) event.cancel();
    }

    private boolean onBinding(boolean isKey, int value, int modifiers) {
        if (!isBinding()) return false;

        if (awaitingKeyRelease) {
            if (!isKey || (value != InputConstants.KEY_RETURN && value != InputConstants.KEY_NUMPADENTER)) return false;

            awaitingKeyRelease = false;
            return false;
        }

        if (moduleToBind.keybind.canBindTo(isKey, value, modifiers)) {
            moduleToBind.keybind.set(isKey, value, modifiers);
            moduleToBind.info("Bound to (highlight)%s(default).", moduleToBind.keybind);
        } else if (value == InputConstants.KEY_ESCAPE) {
            moduleToBind.keybind.set(Keybind.none());
            moduleToBind.info("Removed bind.");
        } else return false;

        MeteorClient.EVENT_BUS.post(ModuleBindChangedEvent.get(moduleToBind));
        moduleToBind = null;

        return true;
    }

    @EventHandler(priority = EventPriority.HIGH)
    private void onKey(KeyInputEvent event) {
        if (event.action == KeyAction.Repeat) return;
        onAction(true, event.key(), event.modifiers(), event.action == KeyAction.Press);
    }

    @EventHandler(priority = EventPriority.HIGH)
    private void onMouseClick(MouseClickEvent event) {
        if (event.action == KeyAction.Repeat) return;
        onAction(false, event.button(), 0, event.action == KeyAction.Press);
    }

    private void onAction(boolean isKey, int value, int modifiers, boolean isPress) {
        if (mc.gui.screen() != null || Input.isKeyPressed(InputConstants.KEY_F3)) return;

        // A bind with modifiers takes precedence over one without, so pressing Ctrl + G does not
        // also toggle a module bound to plain G.
        boolean modifierBindMatched = false;

        for (Module module : moduleInstances.values()) {
            if (module.keybind.hasMods() && module.keybind.matches(isKey, value, modifiers)) {
                modifierBindMatched = true;
                break;
            }
        }

        for (Module module : moduleInstances.values()) {
            if (modifierBindMatched && !module.keybind.hasMods()) continue;

            if (module.keybind.matches(isKey, value, modifiers) && (isPress || (module.toggleOnBindRelease && module.isActive()))) {
                module.toggle();
                module.sendToggledMsg();
            }
        }
    }

    // End of binding

    @EventHandler(priority = EventPriority.HIGHEST + 1)
    private void onOpenScreen(OpenScreenEvent event) {
        if (!Utils.canUpdate()) return;

        for (Module module : moduleInstances.values()) {
            if (module.toggleOnBindRelease && module.isActive()) {
                module.toggle();
                module.sendToggledMsg();
            }
        }
    }

    @EventHandler
    private void onGameJoined(GameJoinedEvent event) {
        synchronized (active) {
            for (Module module : getAll()) {
                if (module.isActive() && !module.runInMainMenu) {
                    MeteorClient.EVENT_BUS.subscribe(module);
                    module.onActivate();
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    private void onGameLeft(GameLeftEvent event) {
        synchronized (active) {
            deactivating = true;
            for (Module module : getAll()) {
                if (module.isActive() && !module.runInMainMenu) {
                    MeteorClient.EVENT_BUS.unsubscribe(module);
                    module.onDeactivate();
                }
            }
            deactivating = false;
        }
    }

    public void disableAll() {
        synchronized (active) {
            for (Module module : getAll()) {
                module.disable();
            }
        }
    }

    @Override
    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();

        ListTag modulesTag = new ListTag();
        for (Module module : getAll()) {
            CompoundTag moduleTag = module.toTag();
            if (moduleTag != null) modulesTag.add(moduleTag);
        }
        tag.put("modules", modulesTag);

        return tag;
    }

    @Override
    public Modules fromTag(CompoundTag tag) {
        disableAll();

        ListTag modulesTag = tag.getListOrEmpty("modules");
        for (Tag moduleTagI : modulesTag) {
            CompoundTag moduleTag = (CompoundTag) moduleTagI;
            Module module = get(moduleTag.getStringOr("name", ""));
            if (module != null) module.fromTag(moduleTag);
        }

        return this;
    }

    // INIT MODULES

    public void add(Module module) {
        // Check if the module's category is registered
        if (!CATEGORIES.contains(module.category)) {
            throw new RuntimeException("Modules.addModule - Module's category was not registered.");
        }

        // Remove the previous module with the same name
        AtomicReference<Module> removedModule = new AtomicReference<>();
        if (moduleInstances.values().removeIf(module1 -> {
            if (module1.name.equals(module.name)) {
                removedModule.set(module1);
                module1.settings.unregisterColorSettings();

                return true;
            }

            return false;
        })) {
            getGroup(removedModule.get().category).remove(removedModule.get());
        }

        // Add the module
        moduleInstances.put(module.getClass(), module);
        getGroup(module.category).add(module);

        // Register color settings for the module
        module.settings.registerColorSettings(module);
    }

    private void initCombat() {
        add(new AutoArmor());
        add(new AutoEXP());
        add(new AutoLog());
        add(new AutoTotem());
        add(new Criticals());
        add(new KillAura());
        add(new Offhand());
    }

    private void initPlayer() {
        add(new AirPlace());
        add(new AntiAFK());
        add(new AntiHunger());
        add(new AutoEat());
        add(new AutoClicker());
        add(new AutoFish());
        add(new AutoMend());
        add(new AutoReplenish());
        add(new AutoTool());
        add(new FakePlayer());
        add(new Portals());
        add(new Rotation());
    }

    private void initMovement() {
        add(new AfkVanillaFly());
        add(new ControlFly());
        add(new ElytraFly());
        add(new NoJumpDelay());
        add(new Pitch40());
        add(new GUIMove());
        add(new SafeWalk());
        add(new Sneak());
        add(new Sprint());
    }

    private void initRender() {
        add(new BetterTooltips());
        add(new BlockESP());
        add(new Breadcrumbs());
        add(new CameraTweaks());
        add(new Chams());
        add(new ESP());
        add(new Freecam());
        add(new FreeLook());
        add(new Fullbright());
        add(new HandView());
        add(new ItemHighlight());
        add(new LightOverlay());
        add(new Marker());
        add(new Nametags());
        add(new NoRender());
        add(new PopChams());
        add(new StorageESP());
        add(new TimeChanger());
        add(new Tracers());
        add(new WallHack());
        add(new Xray());
        add(new Zoom());
    }

    private void initWorld() {
        add(new AutoSign());
        add(new AutoSmelter());
        add(new EndermanLook());
        add(new HighwayBuilder());
        add(new Nuker());
        add(new SpawnProofer());
        add(new Timer());

        if (BaritoneUtils.IS_AVAILABLE) {
        }
    }

    private void initMisc() {
        add(new BetterChat());
        add(new InventoryTweaks());
        add(new Notebot());
        add(new PacketLogger());
        add(new SoundBlocker());
        add(new Swarm());
    }
}
