package net.kiko.client.mannequin;

import com.mojang.blaze3d.platform.NativeImage;
import net.kiko.KikoMod;
import net.kiko.mannequin.Mannequin;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 3D Skin Layers (the "skinlayers3d" mod) on mannequins: the hat, jacket, sleeves and pants are drawn as 3D boxes.
 * Turned on per mannequin in its menu (Style tab). It only does anything when the 3D Skin Layers mod is installed.
 * Everything from that mod is reached by reflection, so this mod needs it neither to build nor to start.
 * (Built in from the "kiko_skinlayers_compat" extension; that extension jar must be removed once this is in.)
 */
public final class MannequinSkinLayers {

    private static boolean tried;
    private static boolean ready;

    private static Object meshHelper;
    private static Method create3DMesh;
    private static Method setInjectedMesh;
    private static Object offHead, offBody, offLeftArm, offLeftArmSlim, offRightArm, offRightArmSlim, offLeftLeg, offRightLeg;
    private static Field configField;
    private static Field enableHat, enableJacket, enableLeftSleeve, enableRightSleeve, enableLeftPants, enableRightPants;
    private static Class<?> injectorClass;

    /** One set of 3D parts per skin texture. */
    private static final class Meshes {
        NativeImage image;
        boolean thin;
        Object head, torso, leftArm, rightArm, leftLeg, rightLeg;
    }

    private static final Map<ResourceLocation, Meshes> CACHE = new LinkedHashMap<>(16, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<ResourceLocation, Meshes> eldest) {
            return size() > 64;
        }
    };

    private MannequinSkinLayers() {}

    private static boolean init() {
        if (tried) return ready;
        tried = true;
        try {
            if (!ModList.get().isLoaded("skinlayers3d")) return false;
            Class<?> api = Class.forName("dev.tr7zw.skinlayers.api.SkinLayersAPI");
            meshHelper = api.getMethod("getMeshHelper").invoke(null);
            Class<?> meshCls = Class.forName("dev.tr7zw.skinlayers.api.Mesh");
            Class<?> helperCls = Class.forName("dev.tr7zw.skinlayers.api.MeshHelper");
            create3DMesh = helperCls.getMethod("create3DMesh", NativeImage.class, int.class, int.class, int.class,
                    int.class, int.class, boolean.class, float.class);
            Class<?> offsetCls = Class.forName("dev.tr7zw.skinlayers.api.OffsetProvider");
            injectorClass = Class.forName("dev.tr7zw.skinlayers.accessor.ModelPartInjector");
            setInjectedMesh = injectorClass.getMethod("setInjectedMesh", meshCls, offsetCls);
            offHead = enumConst(offsetCls, "HEAD");
            offBody = enumConst(offsetCls, "BODY");
            offLeftArm = enumConst(offsetCls, "LEFT_ARM");
            offLeftArmSlim = enumConst(offsetCls, "LEFT_ARM_SLIM");
            offRightArm = enumConst(offsetCls, "RIGHT_ARM");
            offRightArmSlim = enumConst(offsetCls, "RIGHT_ARM_SLIM");
            offLeftLeg = enumConst(offsetCls, "LEFT_LEG");
            offRightLeg = enumConst(offsetCls, "RIGHT_LEG");
            Class<?> base = Class.forName("dev.tr7zw.skinlayers.versionless.ModBase");
            configField = base.getField("config");
            Class<?> cfg = Class.forName("dev.tr7zw.skinlayers.versionless.config.Config");
            enableHat = cfg.getField("enableHat");
            enableJacket = cfg.getField("enableJacket");
            enableLeftSleeve = cfg.getField("enableLeftSleeve");
            enableRightSleeve = cfg.getField("enableRightSleeve");
            enableLeftPants = cfg.getField("enableLeftPants");
            enableRightPants = cfg.getField("enableRightPants");
            ready = true;
            KikoMod.LOGGER.info("[kiko] 3D Skin Layers found: 3D layers available on mannequins");
        } catch (Throwable t) {
            KikoMod.LOGGER.warn("[kiko] 3D Skin Layers is installed but could not be hooked: {}", t.toString());
        }
        return ready;
    }

    private static Object enumConst(Class<?> cls, String name) throws Exception {
        return cls.getField(name).get(null);
    }

    private static void inject(ModelPart part, Object mesh, Object offset) throws Exception {
        setInjectedMesh.invoke(part, mesh, offset);
    }

    private static void clear(PlayerModel<?> m) throws Exception {
        inject(m.hat, null, null);
        inject(m.jacket, null, null);
        inject(m.leftSleeve, null, null);
        inject(m.rightSleeve, null, null);
        inject(m.leftPants, null, null);
        inject(m.rightPants, null, null);
    }

    private static Object mesh(NativeImage img, int w, int h, int d, int u, int v, boolean topPivot, float rotOffset) throws Exception {
        return create3DMesh.invoke(meshHelper, img, w, h, d, u, v, topPivot, rotOffset);
    }

    private static Meshes build(NativeImage img, boolean thin) throws Exception {
        Meshes r = new Meshes();
        r.image = img;
        r.thin = thin;
        r.leftLeg = mesh(img, 4, 12, 4, 0, 48, true, 0.0F);
        r.rightLeg = mesh(img, 4, 12, 4, 0, 32, true, 0.0F);
        int armW = thin ? 3 : 4;
        r.leftArm = mesh(img, armW, 12, 4, 48, 48, true, -2.0F);
        r.rightArm = mesh(img, armW, 12, 4, 40, 32, true, -2.0F);
        r.torso = mesh(img, 8, 12, 4, 16, 32, true, 0.0F);
        r.head = mesh(img, 8, 8, 8, 32, 0, false, 0.6F);
        return r;
    }

    @Mod.EventBusSubscriber(modid = KikoMod.MOD_ID, value = Dist.CLIENT)
    public static final class Events {
        private static boolean failed;

        @SubscribeEvent
        public static void onRender(RenderLivingEvent.Pre<?, ?> event) {
            if (failed || !(event.getEntity() instanceof Mannequin mannequin)) return;
            EntityModel<?> model = event.getRenderer().getModel();
            if (!(model instanceof PlayerModel<?> pm)) return;
            // without the option (or without the mod) make sure no 3D parts are left on this shared model
            boolean want = mannequin.usesSkinLayers3d();
            if (!want && !tried) return; // never touched anything yet
            if (!init()) return;
            try {
                apply(pm, event.getRenderer(), mannequin, want);
            } catch (Throwable t) {
                failed = true;
                KikoMod.LOGGER.warn("[kiko] 3D skin layers on mannequins switched off after an error", t);
            }
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        private static void apply(PlayerModel<?> m, net.minecraft.client.renderer.entity.LivingEntityRenderer<?, ?> renderer,
                                  Mannequin mannequin, boolean want) throws Exception {
            clear(m);
            if (!want) return;
            Object cfg = configField.get(null);
            if (cfg == null) return;
            ResourceLocation tex = ((net.minecraft.client.renderer.entity.EntityRenderer) renderer).getTextureLocation(mannequin);
            if (tex == null) return;
            AbstractTexture t = Minecraft.getInstance().getTextureManager().getTexture(tex);
            if (!(t instanceof DynamicTexture dyn)) return; // only skins that are loaded as images
            NativeImage img = dyn.getPixels();
            if (img == null || img.getWidth() != 64 || img.getHeight() != 64) return;
            boolean thin = mannequin.slimArms();
            Meshes meshes = CACHE.get(tex);
            if (meshes == null || meshes.image != img || meshes.thin != thin) {
                meshes = build(img, thin);
                CACHE.put(tex, meshes);
            }
            // a part that 3D Skin Layers has switched off in its own settings stays a normal flat layer
            if (enableHat.getBoolean(cfg)) inject(m.hat, meshes.head, offHead);
            if (enableJacket.getBoolean(cfg)) inject(m.jacket, meshes.torso, offBody);
            if (enableLeftSleeve.getBoolean(cfg)) inject(m.leftSleeve, meshes.leftArm, thin ? offLeftArmSlim : offLeftArm);
            if (enableRightSleeve.getBoolean(cfg)) inject(m.rightSleeve, meshes.rightArm, thin ? offRightArmSlim : offRightArm);
            if (enableLeftPants.getBoolean(cfg)) inject(m.leftPants, meshes.leftLeg, offLeftLeg);
            if (enableRightPants.getBoolean(cfg)) inject(m.rightPants, meshes.rightLeg, offRightLeg);
        }
    }
}
