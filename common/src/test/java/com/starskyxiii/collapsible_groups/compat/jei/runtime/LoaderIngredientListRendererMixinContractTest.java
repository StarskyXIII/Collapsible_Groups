package com.starskyxiii.collapsible_groups.compat.jei.runtime;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoaderIngredientListRendererMixinContractTest {
	private static final String MIXIN_SOURCE =
		"src/main/java/com/starskyxiii/collapsible_groups/mixin/MixinIngredientListRenderer.java";
	private static final String PLUGIN_SOURCE =
		"src/main/java/com/starskyxiii/collapsible_groups/mixin/CollapsibleGroupsMixinPlugin.java";

	@ParameterizedTest
	@ValueSource(strings = {"fabric", "neoforge"})
	void everyLoaderPreRendersCurrentJeiSlots(String loader) throws IOException {
		Path loaderRoot = root().resolve(loader);
		String source = Files.readString(loaderRoot.resolve(MIXIN_SOURCE));

		assertTrue(source.contains("@Mixin(value = IngredientListRenderer.class, remap = false)"));
		assertTrue(source.contains("private List<IngredientListSlot> slots;"));
		if (loader.equals("fabric")) {
			assertTrue(source.contains("method = \"render\""));
			assertFalse(source.contains(
				"method = \"render(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V\""));
		} else {
			assertTrue(source.contains(
				"method = \"render(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V\""));
		}
		assertTrue(source.contains("at = @At(\"HEAD\")"));
		assertTrue(source.contains("require = 1"));
		assertTrue(source.contains("slot.getOptionalElement()"));
		assertTrue(source.contains("slot.getRenderArea()"));
		assertTrue(source.contains("preRenderElement.drawPreRender"));
	}

	@ParameterizedTest
	@ValueSource(strings = {"fabric", "neoforge"})
	void everyLoaderRegistersRendererMixinAsOptionalJeiIntegration(String loader) throws IOException {
		Path loaderRoot = root().resolve(loader);
		String mixinJson = Files.readString(loaderRoot.resolve("src/main/resources").resolve(
			"collapsible_groups." + loader + ".mixins.json"));
		String plugin = Files.readString(loaderRoot.resolve(PLUGIN_SOURCE));

		assertTrue(mixinJson.contains("\"MixinIngredientListRenderer\""));
		assertTrue(plugin.contains(
			"\"com.starskyxiii.collapsible_groups.mixin.MixinIngredientListRenderer\""));
	}

	@ParameterizedTest
	@ValueSource(strings = {"fabric", "neoforge"})
	void connectedBordersFlushWithoutReadingTheRendererReceiver(String loader) throws IOException {
		String source = Files.readString(root().resolve(loader).resolve(MIXIN_SOURCE));
		String selector = loader.equals("fabric") ? "render"
			: "render(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V";
		assertTrue(source.contains("""
			@Inject(method = "%s", at = @At("TAIL"), require = 1)
				private static void cg$drawConnectedBorders(GuiGraphicsExtractor guiGraphics, CallbackInfo ci) {
					GroupBorderRenderer.renderAndClear(guiGraphics);
			""".formatted(selector)), "render tail must not load the receiver from local slot 0");
	}

	@Test
	void scrollingGridScissorsListRendererToItsArea() throws IOException {
		String grid = "mezz/jei/gui/overlay/ingredients/IngredientGrid";
		List<String> scrollingCalls = new ArrayList<>();
		List<String> contentsCalls = new ArrayList<>();
		try (var stream = getClass().getResourceAsStream("/" + grid + ".class")) {
			new ClassReader(stream).accept(new ClassVisitor(Opcodes.ASM9) {
				@Override
				public MethodVisitor visitMethod(int access, String name, String descriptor, String signature,
					String[] exceptions) {
					return switch (name) {
						case "draw" -> new MethodVisitor(Opcodes.ASM9) {
							@Override
							public void visitMethodInsn(int opcode, String owner, String method, String desc,
								boolean isInterface) {
								if (owner.equals("mezz/jei/common/util/ImmutableRect2i")
									|| method.equals("enableScissor") || method.equals("disableScissor")
									|| (owner.equals(grid) && method.equals("drawContents"))) {
									scrollingCalls.add(method);
								}
							}
						};
						case "drawContents" -> new MethodVisitor(Opcodes.ASM9) {
							@Override
							public void visitMethodInsn(int opcode, String owner, String method, String desc,
								boolean isInterface) {
								if (owner.equals("mezz/jei/gui/overlay/ingredients/IngredientListRenderer")
									&& method.equals("render")) {
									contentsCalls.add(method);
								}
							}
						};
						default -> null;
					};
				}
			}, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
		}

		int scissorStart = scrollingCalls.indexOf("enableScissor");
		int scissorEnd = scrollingCalls.indexOf("disableScissor");
		assertTrue(scissorStart >= 6 && scissorEnd > scissorStart, "grid must scope its scrolling scissor");
		assertEquals(List.of("x", "y", "x", "width", "y", "height"),
			scrollingCalls.subList(scissorStart - 6, scissorStart));
		assertEquals(List.of("drawContents"), scrollingCalls.subList(scissorStart + 1, scissorEnd));
		assertEquals(List.of("render"), contentsCalls);
	}

	private static Path root() {
		return Path.of(System.getProperty("collapsibleGroupsRoot"));
	}
}
