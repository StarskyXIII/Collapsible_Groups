package com.starskyxiii.collapsible_groups.compat.jei.runtime;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.BasicInterpreter;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.Frame;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JeiOverlayInputAbiTest {
    @ParameterizedTest
    @ValueSource(strings = {"fabric", "forge", "neoforge"})
    void packagedRequiredInputHookResolvesExactlyOnceInJei(String loader) throws Exception {
        ClassNode mixin = read(System.getProperty("jeiAbi." + loader + ".mod"),
            "com/starskyxiii/collapsible_groups/mixin/MixinIngredientListOverlay");
        AnnotationNode hook = mixin.methods.stream()
            .filter(method -> method.name.equals("cg$wrapInputHandler"))
            .flatMap(method -> method.visibleAnnotations.stream())
            .filter(annotation -> annotation.desc.equals("Lorg/spongepowered/asm/mixin/injection/ModifyArg;"))
            .findFirst().orElseThrow();
        assertEquals(1, value(hook, "require"));
        assertEquals(1, value(hook, "allow"));
        List<?> selectors = (List<?>) value(hook, "method");
        ClassNode overlay = read(System.getProperty("jeiAbi." + loader + ".jei"),
            "mezz/jei/gui/overlay/IngredientListOverlay");
        var methods = overlay.methods.stream()
            .filter(method -> selectors.contains(method.name + method.desc)).toList();
        assertEquals(1, methods.size(),
            "The required input hook must resolve against the actual " + loader + " JEI artifact");
        var at = (AnnotationNode) value(hook, "at");
        assertEquals("INVOKE", value(at, "value"));
        assertEquals(0, value(hook, "index"));
        String target = (String) value(at, "target");
        MethodNode method = methods.get(0);
        int matches = 0;
        for (int i = 0; i < method.instructions.size(); i++) {
            if (method.instructions.get(i) instanceof MethodInsnNode call
                && target.equals("L" + call.owner + ";" + call.name + call.desc)) {
                assertReceiver(overlay, method, i);
                matches++;
            }
        }
        assertEquals(1, matches, "The controls wrapper must target exactly one call");
    }

    @ParameterizedTest
    @ValueSource(strings = {"fabric", "forge", "neoforge"})
    void packagedSourceChangeHookKeepsAValidReceiverInReleasedJei(String loader) throws Exception {
        ClassNode mixin = read(System.getProperty("jeiAbi." + loader + ".mod"),
            "com/starskyxiii/collapsible_groups/mixin/MixinIngredientFilter");
        AnnotationNode hook = injection(mixin, "cg$onSourceChanged");
        List<?> selectors = (List<?>) value(hook, "method");
        assertEquals("HEAD", injectionPoint(hook));
        var callbacks = Map.of(
            "addIngredient", "(Lmezz/jei/gui/ingredients/IListElementInfo;)V",
            "onIngredientsAdded", "(Lmezz/jei/api/ingredients/IIngredientHelper;Ljava/util/Collection;)V",
            "onIngredientsUpdated", "(Lmezz/jei/api/ingredients/IIngredientHelper;Ljava/util/Collection;)V",
            "onIngredientsRemoved", "(Lmezz/jei/api/ingredients/IIngredientHelper;Ljava/util/Collection;)V",
            "onIngredientVisibilityChanged", "(Lmezz/jei/api/ingredients/ITypedIngredient;Z)V",
            "onIngredientsVisibilityChanged", "(Ljava/util/Collection;Z)V",
            "updateHidden", "()V",
            "markSortIndexesDirty", "()V",
            "rebuildItemFilter", "()V"
        );
        ClassNode filter = read(System.getProperty("jeiAbi." + loader + ".jei"),
            "mezz/jei/gui/ingredients/IngredientFilter");
        assertEquals(callbacks.size(), selectors.size());
        for (var callback : callbacks.entrySet()) {
            String name = callback.getKey();
            String descriptor = callback.getValue();
            var resolved = filter.methods.stream()
                .filter(method -> method.name.equals(name))
                .filter(method -> selectors.contains(method.name) || selectors.contains(method.name + method.desc))
                .toList();
            assertEquals(1, resolved.size(), loader + " JEI must have one target for " + name);
            MethodNode method = resolved.getFirst();
            assertEquals(descriptor, method.desc, name);
            int head = 0;
            while (method.instructions.get(head).getOpcode() < 0) head++;
            assertReceiver(filter, method, head);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"fabric", "forge", "neoforge"})
    void packagedConnectedBorderHookRunsInsideJeiGridScissor(String loader) throws Exception {
        String mod = System.getProperty("jeiAbi." + loader + ".mod");
        String jei = System.getProperty("jeiAbi." + loader + ".jei");
        String ingredients = "mezz/jei/gui/overlay/ingredients/";
        String rendererName = ingredients + "IngredientListRenderer";
        ClassNode mixin = read(mod, "com/starskyxiii/collapsible_groups/mixin/MixinIngredientListRenderer");
        MethodNode borderHook = mixin.methods.stream().filter(method -> method.name.equals("cg$drawConnectedBorders"))
            .findFirst().orElseThrow();
        assertTrue((borderHook.access & Opcodes.ACC_STATIC) != 0,
            "The exit callback must not load local slot 0, which JEI can reuse");
        AnnotationNode hook = injection(mixin, borderHook.name);
        assertEquals("RETURN", injectionPoint(hook));
        assertEquals(1, value(hook, "require"));
        List<?> selectors = (List<?>) value(hook, "method");
        ClassNode renderer = read(jei, rendererName);
        var targets = renderer.methods.stream()
            .filter(method -> selectors.contains(method.name) || selectors.contains(method.name + method.desc))
            .toList();
        assertEquals(1, targets.size());
        MethodNode target = targets.getFirst();

        Type graphics = Type.getArgumentTypes(target.desc)[0];
        assertEquals(Type.getMethodDescriptor(Type.VOID_TYPE, graphics,
            Type.getObjectType("org/spongepowered/asm/mixin/injection/callback/CallbackInfo")), borderHook.desc);
        var frames = analyze(renderer, target);
        int returns = 0;
        for (int i = 0; i < target.instructions.size(); i++) {
            if (target.instructions.get(i).getOpcode() == Opcodes.RETURN) {
                assertNotNull(frames[i], "The render exit must be reachable");
                assertEquals(new BasicValue(graphics), frames[i].getLocal(1),
                    "The static exit callback still needs GuiGraphics in the original argument slot");
                returns++;
            }
        }
        assertTrue(returns > 0, "The required exit callback must have a return to inject at");

        ClassNode grid = read(jei, ingredients + "IngredientGrid");
        MethodNode draw = grid.methods.stream().filter(method -> method.name.equals("draw")).findFirst().orElseThrow();
        MethodNode contents = grid.methods.stream().filter(method -> method.name.equals("drawContents"))
            .findFirst().orElseThrow();
        String enable = loader.equals("fabric") ? "method_44379" : "enableScissor";
        String disable = loader.equals("fabric") ? "method_44380" : "disableScissor";
        String graphicsOwner = graphics.getInternalName();

        // The clipped branch calls drawContents inside the scissor's try/finally block.
        // The unclipped branch can appear before or after that block.
        var contentsCalls = calls(draw).filter(call -> call.owner.equals(grid.name)
            && call.name.equals(contents.name) && call.desc.equals(contents.desc)).toList();
        long clippedCalls = draw.tryCatchBlocks.stream()
            .filter(block -> block.type == null)
            .filter(block -> previousOpcode(block.start) instanceof MethodInsnNode call
                && call.owner.equals(graphicsOwner) && call.name.equals(enable) && call.desc.equals("(IIII)V"))
            .filter(block -> calls(draw).anyMatch(call -> draw.instructions.indexOf(call) >= draw.instructions.indexOf(block.handler)
                && call.owner.equals(graphicsOwner) && call.name.equals(disable) && call.desc.equals("()V")))
            .flatMap(block -> contentsCalls.stream().filter(call -> {
                int index = draw.instructions.indexOf(call);
                return index >= draw.instructions.indexOf(block.start) && index < draw.instructions.indexOf(block.end);
            }))
            .distinct().count();
        assertEquals(1, clippedCalls, "The scrolling grid must draw its contents with the viewport scissor active");
        assertEquals(1, calls(contents).filter(call -> call.owner.equals(rendererName)
            && call.name.equals(target.name) && call.desc.equals(target.desc)).count());
        assertEquals(1, calls(borderHook).filter(call -> call.owner.endsWith("/GroupBorderRenderer")
            && call.name.equals("renderAndClear")).count());
    }

    private static AbstractInsnNode previousOpcode(AbstractInsnNode node) {
        var previous = node.getPrevious();
        while (previous != null && previous.getOpcode() < 0) previous = previous.getPrevious();
        return previous;
    }

    private static Stream<MethodInsnNode> calls(MethodNode method) {
        return StreamSupport.stream(method.instructions.spliterator(), false)
            .filter(MethodInsnNode.class::isInstance).map(MethodInsnNode.class::cast);
    }

    private static AnnotationNode injection(ClassNode mixin, String name) {
        return mixin.methods.stream().filter(method -> method.name.equals(name))
            .flatMap(method -> method.visibleAnnotations.stream())
            .filter(annotation -> annotation.desc.endsWith("/Inject;")).findFirst().orElseThrow();
    }

    private static String injectionPoint(AnnotationNode hook) {
        return (String) value((AnnotationNode) ((List<?>) value(hook, "at")).getFirst(), "value");
    }

    private static void assertReceiver(ClassNode owner, MethodNode method, int instruction) throws Exception {
        var frame = analyze(owner, method)[instruction];
        assertNotNull(frame, "Injection must target reachable bytecode");
        assertEquals(new BasicValue(Type.getObjectType(owner.name)), frame.getLocal(0),
            owner.name + "." + method.name + ": instance callback requires this in local slot 0");
    }

    private static Frame<BasicValue>[] analyze(ClassNode owner, MethodNode method) throws Exception {
        // Preserve exact reference types without loading Minecraft or JEI classes into the test JVM.
        var interpreter = new BasicInterpreter(Opcodes.ASM9) {
            @Override public BasicValue newValue(Type type) {
                if (type != null && (type.getSort() == Type.OBJECT || type.getSort() == Type.ARRAY)) {
                    return new BasicValue(type);
                }
                return super.newValue(type);
            }
        };
        return new Analyzer<BasicValue>(interpreter).analyze(owner.name, method);
    }

    @ParameterizedTest
    @ValueSource(strings = {"fabric", "forge", "neoforge"})
    void packagedRenderHooksCoverEveryNormalExit(String loader) throws Exception {
        ClassNode mixin = read(System.getProperty("jeiAbi." + loader + ".mod"),
            "com/starskyxiii/collapsible_groups/mixin/MixinIngredientListOverlay");
        ClassNode overlay = read(System.getProperty("jeiAbi." + loader + ".jei"),
            "mezz/jei/gui/overlay/IngredientListOverlay");
        for (String name : List.of("cg$drawForegroundPhase", "cg$drawTooltips")) {
            AnnotationNode hook = injection(mixin, name);
            List<?> selectors = (List<?>) value(hook, "method");
            String at = injectionPoint(hook);
            MethodNode target = overlay.methods.stream()
                .filter(method -> selectors.contains(method.name) || selectors.contains(method.name + method.desc))
                .findFirst().orElseThrow();
            int exits = 0;
            for (int i = 0; i < target.instructions.size(); i++) {
                if (target.instructions.get(i).getOpcode() == Opcodes.RETURN) {
                    assertReceiver(overlay, target, i);
                    exits++;
                }
            }
            assertTrue(exits > 0);
            int injectedExits = at.equals("RETURN") ? exits : at.equals("TAIL") ? 1 : 0;
            assertEquals(exits, injectedExits, target.name + ": each exit must draw the group button or tooltip");
        }
    }

    private static ClassNode read(String path, String name) throws IOException {
        assertNotNull(path);
        try (ZipFile jar = new ZipFile(path)) {
            var entry = jar.getEntry(name + ".class");
            assertNotNull(entry, path + ": " + name);
            try (var stream = jar.getInputStream(entry)) {
                ClassNode node = new ClassNode();
                new ClassReader(stream).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                return node;
            }
        }
    }

    private static Object value(AnnotationNode annotation, String key) {
        int index = annotation.values.indexOf(key);
        assertTrue(index >= 0, key);
        return annotation.values.get(index + 1);
    }
}
