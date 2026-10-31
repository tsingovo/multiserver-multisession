package com.wiyuka.multiserver.ui;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.wiyuka.multiserver.MultiServerClient;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.stream.Stream;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.Camera;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.util.Identifier;
import net.minecraft.util.Arm;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryStack;

public final class GlitchRenderer implements AutoCloseable {
    private static final RenderPipeline WORLD = pipeline("chunk_glitch", "fullscreen").withSampler("DepthSampler").build();
    private static final RenderPipeline SHARDS = pipeline("chunk_shards", "chunk_shards")
            .withSampler("DepthSampler").withSampler("AtlasSampler").withUniform("Materials", UniformType.UNIFORM_BUFFER)
            .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST).withDepthWrite(true).build();
    private static final RenderPipeline HOTBAR = pipeline("hotbar_glitch", "fullscreen").withSampler("PreviousSampler").build();
    private static final RenderPipeline BLOOM = pipeline("glitch_bloom", "fullscreen").build();
    private static final Identifier[] MATERIALS = Stream.of("oak_planks", "oak_log", "cobblestone",
            "bookshelf", "diamond_block", "redstone_block", "melon_side", "deepslate_bricks")
            .map(name -> Identifier.ofVanilla("block/" + name)).toArray(Identifier[]::new);
    private static final int UNIFORM_BYTES = 192;
    private Framebuffer scratch;
    private Framebuffer previousHud;
    private GpuBuffer uniforms;
    private GpuBuffer materials;
    private boolean captured;
    private int previousOffhand;
    private long worldPasses;
    private long hudPasses;

    private static RenderPipeline.Builder pipeline(String fragmentShader, String vertexShader) {
        return RenderPipeline.builder(RenderPipelines.POST_EFFECT_PROCESSOR_SNIPPET)
                .withLocation(MultiServerClient.id("pipeline/" + fragmentShader))
                .withVertexShader(MultiServerClient.id("core/" + vertexShader))
                .withFragmentShader(MultiServerClient.id("core/" + fragmentShader))
                .withSampler("SceneSampler")
                .withUniform("Transition", UniformType.UNIFORM_BUFFER)
                .withCull(false);
    }

    public long worldPasses() { return worldPasses; }
    public long hudPasses() { return hudPasses; }
    public boolean hasBuffers() { return scratch != null; }

    void renderWorld(GlitchAnimation animation, Camera camera, Matrix4f view, Matrix4f projection) {
        Framebuffer main = MinecraftClient.getInstance().getFramebuffer();

        if (main.getDepthAttachmentView() == null) return;
        prepare(main);

        int tile = AnimationMath.shardTileSize(main.textureWidth, main.textureHeight);

        writeWorldUniforms(animation, camera, new Matrix4f(projection).mul(view), main, tile);
        writeMaterials();

        copy(main, scratch);
        scratch.copyDepthFrom(main);

        encoder().clearDepthTexture(main.getDepthAttachment(), 1.0);

        draw(main, WORLD, "DepthSampler", scratch.getDepthAttachmentView(), 3, false);

        //

        int vertices = AnimationMath.shardVertexCount(main.textureWidth, main.textureHeight, tile);
        draw(main, SHARDS, "DepthSampler", scratch.getDepthAttachmentView(), vertices, true);
        apply(main, BLOOM, null, null);
        worldPasses++;
        animation.worldFrameRendered();
    }

    private void writeWorldUniforms(GlitchAnimation animation, Camera camera, Matrix4f viewProjection, Framebuffer main, int tile) {
        var pos = camera.getCameraPos();

        try (MemoryStack stack = MemoryStack.stackPush()) {
            var data = Std140Builder.onStack(stack, UNIFORM_BYTES)
                    .putMat4f(new Matrix4f(viewProjection).invert())
                    .putMat4f(viewProjection)
                    .putVec4(AnimationMath.wrappedCameraCoordinate(pos.x), (float) pos.y,
                            AnimationMath.wrappedCameraCoordinate(pos.z), animation.direction())
                    .putVec4(animation.worldProgress(), animation.incoming() ? 1 : 0, animation.seconds(), 0)
                    .putVec4(main.textureWidth, main.textureHeight, tile, 0)
                    .putVec4(animation.charge(), animation.flash(), animation.shake(), animation.wave());

            encoder().writeToBuffer(uniforms.slice(), data.get());
        }
    }

    private void writeMaterials() {
        var atlas = blockAtlas();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var rectangles = Std140Builder.onStack(stack, MATERIALS.length * 16);
            for (var id : MATERIALS) {
                var sprite = atlas.getSprite(id);
                rectangles.putVec4(sprite.getMinU(), sprite.getMinV(), sprite.getMaxU(), sprite.getMaxV());
            }
            encoder().writeToBuffer(materials.slice(), rectangles.get());
        }
    }

    void renderHud(GlitchAnimation animation) {
        var client          = MinecraftClient.getInstance();
        Framebuffer main    = client.getFramebuffer();
        prepare(main);
        if (!captured) {
            copy(main, previousHud);
            previousOffhand = offhandSide(client);
            captured = true;
        }
        if (client.options.hudHidden || client.currentScreen != null || client.getOverlay() != null) return;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var data = Std140Builder.onStack(stack, UNIFORM_BYTES).putMat4f(new Matrix4f()).putMat4f(new Matrix4f())
                    .putVec4(client.getWindow().getScaledWidth(), client.getWindow().getScaledHeight(), previousOffhand, offhandSide(client))
                    .putVec4(animation.hudStrength(), animation.hudSettle(), animation.seconds(), animation.incoming() ? 1 : 0)
                    .putVec4(main.textureWidth, main.textureHeight, 0, 0).putVec4(0, 0, 0, -1);
            encoder().writeToBuffer(uniforms.slice(), data.get());
        }
        apply(main, HOTBAR, "PreviousSampler", previousHud.getColorAttachmentView());
        hudPasses++;
    }

    private static int offhandSide(MinecraftClient client) {
        if (client.player == null || client.player.getOffHandStack().isEmpty()) return 0;
        return client.player.getMainArm() == Arm.RIGHT ? -1 : 1;
    }

    private static SpriteAtlasTexture blockAtlas() {
        return (SpriteAtlasTexture) MinecraftClient.getInstance().getTextureManager().getTexture(SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE);
    }

    private void prepare(Framebuffer main) {
        if (
                 scratch               != null
             && (scratch.textureWidth  != main.textureWidth
             ||  scratch.textureHeight != main.textureHeight)
        ) close();

        if (scratch == null) {
            scratch     = new SimpleFramebuffer("MultiServer transition", main.textureWidth, main.textureHeight, true);
            previousHud = new SimpleFramebuffer("MultiServer previous hotbar", main.textureWidth, main.textureHeight, false);
            uniforms    = RenderSystem.getDevice().createBuffer(() -> "MultiServer transition uniforms",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, UNIFORM_BYTES);
            materials   = RenderSystem.getDevice().createBuffer(() -> "MultiServer glitch materials",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, MATERIALS.length * 16L);
        }
    }

    private void apply(Framebuffer main, RenderPipeline pipeline, String secondSampler,
                       GpuTextureView secondTexture) {
        copy(main, scratch);
        draw(main, pipeline, secondSampler, secondTexture, 3, false);
    }

    private void draw(Framebuffer main, RenderPipeline pipeline, String secondSampler,
                      GpuTextureView secondTexture, int vertices, boolean depth) {
        try (var pass = encoder().createRenderPass(
                () -> "MultiServer glitch", main.getColorAttachmentView(), OptionalInt.empty(),
                depth ? main.getDepthAttachmentView() : null, OptionalDouble.empty())) {
            pass.setPipeline(pipeline);
            pass.setUniform("Transition", uniforms);
            var sampler = RenderSystem.getSamplerCache().get(FilterMode.NEAREST);
            pass.bindTexture("SceneSampler", scratch.getColorAttachmentView(), sampler);
            if (secondSampler != null) pass.bindTexture(secondSampler, secondTexture, sampler);
            if (pipeline == SHARDS) {
                pass.setUniform("Materials", materials);
                pass.bindTexture("AtlasSampler", blockAtlas().getGlTextureView(), sampler);
            }
            pass.draw(0, vertices);
        }
    }

    private static void copy(Framebuffer from, Framebuffer to) {
        encoder().copyTextureToTexture(from.getColorAttachment(),
                to.getColorAttachment(), 0, 0, 0, 0, 0, from.textureWidth, from.textureHeight);
    }

    private static CommandEncoder encoder() {
        return RenderSystem.getDevice().createCommandEncoder();
    }

    @Override
    public void close() {
        if (scratch     != null) scratch.delete();
        if (previousHud != null) previousHud.delete();
        if (uniforms    != null) uniforms.close();
        if (materials   != null) materials.close();
        scratch          = null;
        previousHud      = null;
        uniforms         = null;
        materials        = null;
        captured         = false;
    }
}
