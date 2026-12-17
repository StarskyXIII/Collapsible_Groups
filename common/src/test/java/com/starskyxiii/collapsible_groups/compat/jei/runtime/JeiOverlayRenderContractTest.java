package com.starskyxiii.collapsible_groups.compat.jei.runtime;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.List;

import static com.starskyxiii.collapsible_groups.compat.jei.runtime.JeiInputAbiTest.method;
import static com.starskyxiii.collapsible_groups.compat.jei.runtime.JeiInputAbiTest.read;
import static com.starskyxiii.collapsible_groups.compat.jei.runtime.JeiInputAbiTest.readMixin;
import static com.starskyxiii.collapsible_groups.compat.jei.runtime.JeiInputAbiTest.value;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JeiOverlayRenderContractTest {
	private static final String GUI_EVENT_HANDLER =
		"mezz/jei/gui/events/GuiEventHandler.class";
	private static final String OVERLAY_OWNER =
		"mezz/jei/gui/overlay/IngredientListOverlay";

	@Test
	void productionRenderPathCallsIngredientOverlayScreenPhase() throws IOException {
		assertProductionCall(
			"drawOverlays",
			"drawScreen",
			"(Lnet/minecraft/client/Minecraft;Lnet/minecraft/client/gui/GuiGraphics;IIF)V"
		);
	}

	@Test
	void connectedBordersDrawBeforeSmoothScrollScissorIsReleased() throws IOException {
		try (InputStream stream = getClass().getClassLoader().getResourceAsStream(
			"mezz/jei/gui/overlay/ingredients/IngredientGrid.class")) {
			assertNotNull(stream);
			var grid = read(stream.readAllBytes());
			List<String> drawCalls = calls(method(grid, "draw")).stream().map(c -> c.name).toList();
			int enable = drawCalls.indexOf("enableScissor");
			int contents = drawCalls.indexOf("drawContents");
			int disable = drawCalls.indexOf("disableScissor");
			assertTrue(enable >= 0 && enable < contents && contents < disable, drawCalls.toString());
			assertTrue(calls(method(grid, "drawContents")).stream().anyMatch(c ->
				c.owner.equals("mezz/jei/gui/overlay/ingredients/IngredientListRenderer") && c.name.equals("render")));
		}
		for (String loader : List.of("forge", "fabric")) {
			var hook = method(readMixin(loader, "MixinIngredientListRenderer"), "cg$drawConnectedBorders");
			var injection = hook.visibleAnnotations.stream()
				.filter(a -> a.desc.endsWith("/Inject;")).findFirst().orElseThrow();
			assertEquals(1, value(injection, "require"), loader);
			var at = (AnnotationNode) ((List<?>) value(injection, "at")).get(0);
			assertEquals("RETURN", value(at, "value"), loader);
			assertTrue(calls(hook).stream().anyMatch(c -> c.name.equals("renderAndClear")
				&& c.owner.endsWith("/GroupBorderRenderer")), loader);
		}
	}

	private static List<MethodInsnNode> calls(MethodNode method) {
		return Arrays.stream(method.instructions.toArray())
			.filter(MethodInsnNode.class::isInstance).map(MethodInsnNode.class::cast).toList();
	}

	private static void assertProductionCall(String callerName, String targetName, String targetDescriptor)
		throws IOException {
		ClassLoader classLoader = JeiOverlayRenderContractTest.class.getClassLoader();
		try (InputStream stream = classLoader.getResourceAsStream(GUI_EVENT_HANDLER)) {
			assertNotNull(stream, "JEI GuiEventHandler bytecode must be present on the test classpath");
			ProductionCallVisitor visitor = new ProductionCallVisitor(callerName, targetName, targetDescriptor);
			new ClassReader(stream).accept(visitor, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
			assertTrue(visitor.callerFound, () -> "JEI production caller was not found: " + callerName);
			assertTrue(visitor.targetCallFound, () ->
				callerName + " must INVOKEVIRTUAL " + OVERLAY_OWNER + "." + targetName + targetDescriptor);
		}
	}

	private static final class ProductionCallVisitor extends ClassVisitor {
		private final String callerName;
		private final String targetName;
		private final String targetDescriptor;
		private boolean callerFound;
		private boolean targetCallFound;

		private ProductionCallVisitor(String callerName, String targetName, String targetDescriptor) {
			super(Opcodes.ASM9);
			this.callerName = callerName;
			this.targetName = targetName;
			this.targetDescriptor = targetDescriptor;
		}

		@Override
		public MethodVisitor visitMethod(int access, String name, String descriptor, String signature,
			String[] exceptions) {
			if (!callerName.equals(name)) return null;
			callerFound = true;
			return new MethodVisitor(Opcodes.ASM9) {
				@Override
				public void visitMethodInsn(int opcode, String owner, String name, String descriptor,
					boolean isInterface) {
					if (opcode == Opcodes.INVOKEVIRTUAL
						&& OVERLAY_OWNER.equals(owner)
						&& targetName.equals(name)
						&& targetDescriptor.equals(descriptor)) {
						targetCallFound = true;
					}
				}
			};
		}
	}
}
