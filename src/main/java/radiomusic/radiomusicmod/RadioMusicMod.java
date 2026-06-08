package radiomusic.radiomusicmod;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Color;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.item.ItemGroup;

public class RadioMusicMod implements ModInitializer {
    public static final String MOD_ID = "radiomusicmod";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static final SmartphoneItem MINECRAFT_SMARTPHONE = new SmartphoneItem();
    public static final ItemGroup SMARTPHONE_GROUP = FabricItemGroup.builder()
            .icon(() -> new ItemStack(MINECRAFT_SMARTPHONE)) // Ikona zakładki to nasz telefon
            .displayName(Text.translatable("itemGroup.radiomusicmod.smartphone_group"))
            .entries((context, entries) -> {
                entries.add(MINECRAFT_SMARTPHONE); // Dodajemy telefon do zakładki
            })
            .build();
    @Override
    public void onInitialize() {
        LOGGER.info("Inicjalizacja Minecraft Smartphone [Z Menu Startowym i Rozdzielczoscia]...");
        Registry.register(Registries.ITEM, new Identifier(MOD_ID, "minecraft_smartphone"), MINECRAFT_SMARTPHONE);
        Registry.register(Registries.ITEM_GROUP, new Identifier(MOD_ID, "smartphone_group"), SMARTPHONE_GROUP);
        ConfigManager.loadConfigs();
    }

    public static class SmartphoneItem extends Item {
        public SmartphoneItem() {
            super(new Item.Settings().maxCount(1));
        }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            if (world.isClient) {
                MinecraftClient.getInstance().setScreen(new SmartphoneScreen());
            }
            return TypedActionResult.success(user.getStackInHand(hand));
        }
    }

    // ==========================================
    // SYSTEM KONFIGURACJI JSON
    // ==========================================
    public static class GameConfig {
        public static class MainConfig {
            public String backgroundColor = "#121212";
            public double renderDistance = 32.0;
            public double movementSpeed = 0.23;
            public double mouseSensitivity = 0.20;
            public boolean survivalMode = true;
        }

        public static class MiniBlock {
            public int id;
            public String name;
            public String color;
            public String toolType;

            public MiniBlock(int id, String name, String color, String toolType) {
                this.id = id; this.name = name; this.color = color; this.toolType = toolType;
            }
        }

        public static class ModBlocksConfig {
            public List<MiniBlock> blocks = new ArrayList<>();
        }
    }

    public static class ConfigManager {
        private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
        private static final Path CONFIG_DIR = FabricLoader.getInstance().getConfigDir().resolve("mcsmart");

        public static GameConfig.MainConfig mainConfig = new GameConfig.MainConfig();
        public static GameConfig.ModBlocksConfig blocksConfig = new GameConfig.ModBlocksConfig();

        public static void loadConfigs() {
            try {
                Files.createDirectories(CONFIG_DIR);
                Files.createDirectories(CONFIG_DIR.resolve("mods"));

                File configFile = FabricLoader.getInstance().getConfigDir().resolve("mcsmart_config.json").toFile();
                if (!configFile.exists()) {
                    String json = GSON.toJson(mainConfig);
                    try (FileWriter writer = new FileWriter(configFile)) { writer.write(json); }
                } else {
                    try (FileReader reader = new FileReader(configFile)) { mainConfig = GSON.fromJson(reader, GameConfig.MainConfig.class); }
                }

                File modsFile = CONFIG_DIR.resolve("mods/custom_blocks.json").toFile();
                if (!modsFile.exists()) {
                    blocksConfig.blocks.add(new GameConfig.MiniBlock(1, "Stone", "#858585", "pickaxe"));
                    blocksConfig.blocks.add(new GameConfig.MiniBlock(2, "Dirt", "#966c4b", "none"));
                    blocksConfig.blocks.add(new GameConfig.MiniBlock(3, "Grass", "#6bb03c", "none"));
                    blocksConfig.blocks.add(new GameConfig.MiniBlock(4, "Wood", "#b37b54", "axe"));
                    blocksConfig.blocks.add(new GameConfig.MiniBlock(5, "Leaves", "#447a2f", "none"));
                    blocksConfig.blocks.add(new GameConfig.MiniBlock(6, "Diamond Ore", "#5cd6ff", "pickaxe"));
                    blocksConfig.blocks.add(new GameConfig.MiniBlock(7, "Diamond Block", "#70f3ff", "pickaxe"));
                    blocksConfig.blocks.add(new GameConfig.MiniBlock(8, "Planks", "#c79965", "axe"));
                    blocksConfig.blocks.add(new GameConfig.MiniBlock(9, "Bedrock", "#3a3a3a", "none"));
                    blocksConfig.blocks.add(new GameConfig.MiniBlock(10, "Obsidian", "#201836", "pickaxe"));

                    String json = GSON.toJson(blocksConfig);
                    try (FileWriter writer = new FileWriter(modsFile)) { writer.write(json); }
                } else {
                    try (FileReader reader = new FileReader(modsFile)) { blocksConfig = GSON.fromJson(reader, GameConfig.ModBlocksConfig.class); }
                }
            } catch (IOException e) {
                LOGGER.error("Błąd ładowania JSON", e);
            }
        }
    }

    // ==========================================
    // ROZSZERZONY SILNIK SMARTFONA 3D Z MENU
    // ==========================================
    public static class SmartphoneScreen extends Screen {
        // Dynamiczny świat alokowany przy starcie
        private boolean gameStarted = false;
        private int W_X = 80, W_Y = 32, W_Z = 80;
        private byte[][][] worldMatrix;

        // Opcje wybrane w menu przedstartowym
        private int selGameMode = 0;    // 0 = Survival, 1 = Creative
        private int selRenderDist = 32; // 16, 24, 32, 40, 48
        private int selMobs = 1;        // 0 = Wyłączone, 1 = Włączone
        private int selWorldSize = 80;  // 48, 80, 112
        private int selResW = 220;      // Szerokość rozdzielczości okna renderowania
        private int selResH = 160;      // Wysokość rozdzielczości okna renderowania

        // Stan gracza
        private double playerX = 40.0, playerY = 16.0, playerZ = 40.0;
        private double verticalVelocity = 0.0;
        private double yaw = 0.0;
        private double pitch = 0.0;

        private final int[] blockInventory = new int[12];
        private int activeSlot = 0;
        private int hp = 20;
        private int diamondsCollected = 0;
        private String selectedTool = "Hand";

        private double lastMouseX = -1;
        private double lastMouseY = -1;

        private boolean isChatOpen = false;
        private String chatInput = "";
        private String lastChatFeedback = "Wpisz /help na czacie (ENTER)";
        private int feedbackTimer = 140;
        private int zombieHitCooldown = 0;

        public static class Mob3D {
            double x, y, z;
            String type;
            int rgbColor;

            Mob3D(double x, double y, double z, String type, int rgbColor) {
                this.x = x; this.y = y; this.z = z; this.type = type; this.rgbColor = rgbColor;
            }
        }
        private final List<Mob3D> activeMobs = new ArrayList<>();

        public SmartphoneScreen() {
            super(Text.literal("Minecraft Smartphone Screen"));

            blockInventory[1] = 50;
            blockInventory[2] = 50;
            blockInventory[3] = 50;
            blockInventory[8] = 50;

            // Synchronizacja ustawień początkowych menu z plikiem configu
            this.selGameMode = ConfigManager.mainConfig.survivalMode ? 0 : 1;
            this.selRenderDist = (int) ConfigManager.mainConfig.renderDistance;
        }

        // Metoda wywoływana przy kliknięciu przycisku START
        private void startGame() {
            this.W_X = selWorldSize;
            this.W_Z = selWorldSize;
            this.worldMatrix = new byte[W_X][W_Y][W_Z];

            this.playerX = W_X / 2.0;
            this.playerZ = W_Z / 2.0;

            ConfigManager.mainConfig.survivalMode = (selGameMode == 0);
            ConfigManager.mainConfig.renderDistance = selRenderDist;

            generateProceduralTerrain();

            activeMobs.clear();
            if (selMobs == 1) {
                activeMobs.add(new Mob3D(playerX - 6.0, 12.0, playerZ - 6.0, "Cow", new Color(130, 85, 50).getRGB()));
                activeMobs.add(new Mob3D(playerX + 6.0, 12.0, playerZ + 6.0, "Zombie", new Color(45, 155, 60).getRGB()));
            }

            this.gameStarted = true;
        }

        private void generateProceduralTerrain() {
            Random rand = new Random();
            for (int x = 0; x < W_X; x++) {
                for (int z = 0; z < W_Z; z++) {
                    worldMatrix[x][0][z] = 9;

                    double wave1 = Math.sin(x * 0.14) * Math.cos(z * 0.14) * 3.5;
                    double wave2 = Math.sin(x * 0.05) * 2.2;
                    int height = 7 + (int)(wave1 + wave2);

                    if (height >= W_Y - 5) height = W_Y - 6;
                    if (height < 2) height = 2;

                    for (int y = 1; y < height; y++) {
                        if (y < height - 2) {
                            worldMatrix[x][y][z] = (y == 2 && rand.nextInt(100) < 12) ? (byte)6 : (byte)1;
                        } else {
                            worldMatrix[x][y][z] = 2;
                        }
                    }
                    worldMatrix[x][height][z] = 3;

                    if (x > 4 && x < W_X - 5 && z > 4 && z < W_Z - 5 && height < W_Y - 8) {
                        if (rand.nextInt(100) < 5) {
                            generateTree(x, height + 1, z);
                        }
                    }
                }
            }
            playerY = getTerrainHeight((int)playerX, (int)playerZ) + 2.5;
        }

        private void generateTree(int tx, int ty, int tz) {
            for (int h = 0; h < 4; h++) {
                if (ty + h < W_Y) worldMatrix[tx][ty + h][tz] = 4;
            }
            int leafBase = ty + 3;
            for (int lx = tx - 2; lx <= tx + 2; lx++) {
                for (int lz = tz - 2; lz <= tz + 2; lz++) {
                    for (int ly = leafBase; ly <= leafBase + 1; ly++) {
                        if (lx >= 0 && lx < W_X && lz >= 0 && lz < W_Z && ly < W_Y) {
                            if (Math.abs(lx - tx) + Math.abs(lz - tz) <= 3) {
                                worldMatrix[lx][ly][lz] = 5;
                            }
                        }
                    }
                }
            }
        }

        private int getTerrainHeight(int x, int z) {
            if (x < 0 || x >= W_X || z < 0 || z >= W_Z) return 5;
            for (int y = W_Y - 1; y >= 0; y--) {
                int b = worldMatrix[x][y][z];
                if (b > 0 && b != 5) return y;
            }
            return 5;
        }

        private boolean checkCollision(double px, double py, double pz) {
            if (!gameStarted || worldMatrix == null) return false;
            double minX = px - 0.28;
            double maxX = px + 0.28;
            double minY = py - 1.50;
            double maxY = py + 0.15;
            double minZ = pz - 0.28;
            double maxZ = pz + 0.28;

            int xStart = (int) Math.floor(minX);
            int xEnd = (int) Math.floor(maxX);
            int yStart = (int) Math.floor(minY);
            int yEnd = (int) Math.floor(maxY);
            int zStart = (int) Math.floor(minZ);
            int zEnd = (int) Math.floor(maxZ);

            for (int x = xStart; x <= xEnd; x++) {
                for (int y = yStart; y <= yEnd; y++) {
                    for (int z = zStart; z <= zEnd; z++) {
                        if (x < 0 || x >= W_X || y < 0 || y >= W_Y || z < 0 || z >= W_Z) return true;
                        if (worldMatrix[x][y][z] > 0) return true;
                    }
                }
            }
            return false;
        }

        @Override
        public void render(DrawContext context, int mouseX, int mouseY, float delta) {
            int outerBg = Color.decode(ConfigManager.mainConfig.backgroundColor).getRGB();
            context.fill(0, 0, this.width, this.height, outerBg);

            long window = MinecraftClient.getInstance().getWindow().getHandle();

            // =========================================================================
            // RENDEROWANIE MENU PRZEDSTARTOWEGO
            // =========================================================================
            if (!gameStarted) {
                GLFW.glfwSetInputMode(window, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_NORMAL);

                int menuW = 260, menuH = 220;
                int viewX = (this.width - menuW) / 2;
                int viewY = (this.height - menuH) / 2;

                // Tło obudowy i ekranu menu
                context.fill(viewX - 4, viewY - 4, viewX + menuW + 4, viewY + menuH + 4, 0xFF444444);
                context.fill(viewX, viewY, viewX + menuW, viewY + menuH, 0xFF1E1E1E);

                context.drawCenteredTextWithShadow(this.textRenderer, "USTAWIENIA SMARTFONA", viewX + menuW / 2, viewY + 12, 0x00FF00);

                // Przycisk 1: Tryb Gry
                context.fill(viewX + 10, viewY + 35, viewX + menuW - 10, viewY + 53, 0xFF2D2D2D);
                context.drawText(this.textRenderer, "Tryb Gry: " + (selGameMode == 0 ? "§cSurvival" : "§bCreative"), viewX + 18, viewY + 40, 0xFFFFFF, false);

                // Przycisk 2: Render Distance
                context.fill(viewX + 10, viewY + 60, viewX + menuW - 10, viewY + 78, 0xFF2D2D2D);
                context.drawText(this.textRenderer, "Zasięg renderowania: §e" + selRenderDist + " bloków", viewX + 18, viewY + 65, 0xFFFFFF, false);

                // Przycisk 3: Moby
                context.fill(viewX + 10, viewY + 85, viewX + menuW - 10, viewY + 103, 0xFF2D2D2D);
                context.drawText(this.textRenderer, "Moby i potwory: " + (selMobs == 1 ? "§aWłączone" : "§7Wyłączone"), viewX + 18, viewY + 90, 0xFFFFFF, false);

                // Przycisk 4: Rozmiar Świata
                context.fill(viewX + 10, viewY + 110, viewX + menuW - 10, viewY + 128, 0xFF2D2D2D);
                String sSize = selWorldSize == 48 ? "Mały (48x48)" : selWorldSize == 80 ? "Średni (80x80)" : "Duży (112x112)";
                context.drawText(this.textRenderer, "Rozmiar świata: §b" + sSize, viewX + 18, viewY + 115, 0xFFFFFF, false);

                // Przycisk 5: Rozdzielczość (Dostosowana do wytycznych użytkownika)
                context.fill(viewX + 10, viewY + 135, viewX + menuW - 10, viewY + 153, 0xFF2D2D2D);
                context.drawText(this.textRenderer, "Rozdzielczość: §d" + selResW + "x" + selResH, viewX + 18, viewY + 140, 0xFFFFFF, false);

                // Przycisk Główny: START GAME
                context.fill(viewX + 10, viewY + 175, viewX + menuW - 10, viewY + 205, 0xFF006400);
                context.drawCenteredTextWithShadow(this.textRenderer, "§a§l[ URUCHOM SMARTFONA ]", viewX + menuW / 2, viewY + 184, 0xFFFFFF);

                super.render(context, mouseX, mouseY, delta);
                return;
            }

            // =========================================================================
            // RENDEROWANIE ROZGRYWKI 3D (PO URUCHOMIENIU)
            // =========================================================================
            int viewW = selResW, viewH = selResH;
            int viewX = (this.width - viewW) / 2;
            int viewY = (this.height - viewH) / 2;
            context.fill(viewX - 4, viewY - 4, viewX + viewW + 4, viewY + viewH + 4, 0xFF333333);
            context.fill(viewX, viewY, viewX + viewW, viewY + viewH, 0xFF000000);

            if (!isChatOpen) {
                GLFW.glfwSetInputMode(window, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_DISABLED);
                handleContinuousInput();
                handleMouseLook();
            } else {
                GLFW.glfwSetInputMode(window, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_NORMAL);
            }
            handleMobAI(viewX, viewY, viewW, viewH, context);

            // RENDEROWANIE PROMIENIOWE SYSTEMU 3D
            double radYaw = Math.toRadians(this.yaw);
            double radPitch = Math.toRadians(this.pitch);
            double cosY = Math.cos(radYaw), sinY = Math.sin(radYaw);
            double cosP = Math.cos(radPitch), sinP = Math.sin(radPitch);

            int pixelStep = 2;
            double maxDist = selRenderDist;

            for (int sx = 0; sx < viewW; sx += pixelStep) {
                double normX = (sx - viewW / 2.0) / (viewH / 2.0);
                for (int sy = 0; sy < viewH; sy += pixelStep) {
                    double normY = (sy - viewH / 2.0) / (viewH / 2.0);
                    double correctedNormY = -normY;

                    double rx = normX;
                    double ry = correctedNormY;
                    double rz = 1.0;

                    double rotY1 = ry * cosP - rz * sinP;
                    double rotZ1 = ry * sinP + rz * cosP;

                    double rayDirX = rx * cosY + rotZ1 * sinY;
                    double rayDirZ = -rx * sinY + rotZ1 * cosY;
                    double rayDirY = rotY1;

                    double len = Math.sqrt(rayDirX * rayDirX + rayDirY * rayDirY + rayDirZ * rayDirZ);
                    rayDirX /= len; rayDirY /= len; rayDirZ /= len;

                    double hitDist = 0.0;
                    boolean hit = false;
                    int hitBlockId = 0;

                    while (hitDist < maxDist) {
                        hitDist += 0.20;
                        int cx = (int) Math.floor(playerX + rayDirX * hitDist);
                        int cy = (int) Math.floor(playerY + rayDirY * hitDist);
                        int cz = (int) Math.floor(playerZ + rayDirZ * hitDist);

                        if (cx >= 0 && cx < W_X && cy >= 0 && cy < W_Y && cz >= 0 && cz < W_Z) {
                            int bId = worldMatrix[cx][cy][cz];
                            if (bId > 0) {
                                hit = true;
                                hitBlockId = bId;
                                break;
                            }
                        } else {
                            break;
                        }
                    }

                    if (hit) {
                        int baseColor = fetchBlockColor(hitBlockId);
                        double factor = 1.0 - (hitDist / maxDist);
                        context.fill(viewX + sx, viewY + sy, viewX + sx + pixelStep, viewY + sy + pixelStep, applyDepthShading(baseColor, factor));
                    } else {
                        int skyColor = (rayDirY > 0) ? applyDepthShading(0xFF88C4FF, Math.max(0.5, rayDirY)) : 0xFF18202A;
                        context.fill(viewX + sx, viewY + sy, viewX + sx + pixelStep, viewY + sy + pixelStep, skyColor);
                    }
                }
            }

            // Celownik
            int cX = viewX + viewW / 2;
            int cY = viewY + viewH / 2;
            context.fill(cX - 3, cY, cX + 4, cY + 1, 0xFFFFFFFF);
            context.fill(cX, cY - 3, cX + 1, cY + 4, 0xFFFFFFFF);

            // Interfejs HUD gry
            String activeBlockName = "Powietrze";
            int activeBlockId = 1;
            if (ConfigManager.blocksConfig.blocks != null && activeSlot < ConfigManager.blocksConfig.blocks.size()) {
                GameConfig.MiniBlock mb = ConfigManager.blocksConfig.blocks.get(activeSlot);
                activeBlockName = mb.name;
                activeBlockId = mb.id;
            }

            context.drawText(this.textRenderer, "Slot " + (activeSlot + 1) + ": " + activeBlockName + " (" + blockInventory[activeBlockId] + " szt.)", viewX + 4, viewY + 4, 0xFFFFFF, true);
            context.drawText(this.textRenderer, "Narzedzie: " + selectedTool, viewX + 4, viewY + 14, 0xDDDDDD, true);
            context.drawText(this.textRenderer, "Diamenty: 💎 " + diamondsCollected, viewX + 4, viewY + 24, 0x00FFFF, true);

            if (selGameMode == 0) {
                context.drawText(this.textRenderer, "HP Telefonu: ❤️ " + hp + " / 20", viewX + 4, viewY + viewH - 12, 0xFF5555, true);
            }

            if (feedbackTimer > 0 && !isChatOpen) {
                context.drawText(this.textRenderer, lastChatFeedback, viewX + 4, viewY + viewH - 24, 0xFFFF55, true);
                feedbackTimer--;
            }
            if (isChatOpen) {
                context.fill(viewX, viewY + viewH - 14, viewX + viewW, viewY + viewH, 0xCC000000);
                context.drawText(this.textRenderer, "> " + chatInput + "_", viewX + 4, viewY + viewH - 11, 0x55FF55, false);
            }

            // Panel boczny monitora Minecrafta
            int infoX = viewX + viewW + 12;
            context.drawText(this.textRenderer, "=== AKTYWNE PARAMETRY ===", infoX, viewY, 0x00FF00, false);
            context.drawText(this.textRenderer, "* Swiat: " + W_X + "x" + W_Z, infoX, viewY + 15, 0xFFFFFF, false);
            context.drawText(this.textRenderer, "* Okno: " + viewW + "x" + viewH, infoX, viewY + 27, 0xFFFFFF, false);
            context.drawText(this.textRenderer, "* Render: " + selRenderDist + " bl.", infoX, viewY + 39, 0xFFFFFF, false);
            context.drawText(this.textRenderer, "[SPACJA] - Skok", infoX, viewY + 54, 0xFAAA00, false);

            int textOffset = 72;
            if (ConfigManager.blocksConfig.blocks != null) {
                for (int i = 0; i < Math.min(6, ConfigManager.blocksConfig.blocks.size()); i++) {
                    GameConfig.MiniBlock mb = ConfigManager.blocksConfig.blocks.get(i);
                    context.drawText(this.textRenderer, "- " + mb.name + ": " + blockInventory[mb.id] + "x", infoX, viewY + textOffset, 0xBBBBBB, false);
                    textOffset += 11;
                }
            }

            super.render(context, mouseX, mouseY, delta);
        }

        private void handleContinuousInput() {
            long window = MinecraftClient.getInstance().getWindow().getHandle();
            double speed = ConfigManager.mainConfig.movementSpeed;
            double radYaw = Math.toRadians(this.yaw);

            double fwdX = Math.sin(radYaw);
            double fwdZ = Math.cos(radYaw);
            double sideX = Math.cos(radYaw);
            double sideZ = -Math.sin(radYaw);

            double moveX = 0;
            double moveZ = 0;

            if (InputUtil.isKeyPressed(window, GLFW.GLFW_KEY_W)) { moveX += fwdX * speed; moveZ += fwdZ * speed; }
            if (InputUtil.isKeyPressed(window, GLFW.GLFW_KEY_S)) { moveX -= fwdX * speed; moveZ -= fwdZ * speed; }
            if (InputUtil.isKeyPressed(window, GLFW.GLFW_KEY_A)) { moveX -= sideX * speed; moveZ -= sideZ * speed; }
            if (InputUtil.isKeyPressed(window, GLFW.GLFW_KEY_D)) { moveX += sideX * speed; moveZ += sideZ * speed; }

            if (moveX != 0) {
                if (!checkCollision(playerX + moveX, playerY, playerZ)) {
                    playerX += moveX;
                } else if (!checkCollision(playerX + moveX, playerY + 0.5, playerZ)) {
                    playerX += moveX;
                    playerY += 0.12;
                }
            }

            if (moveZ != 0) {
                if (!checkCollision(playerX, playerY, playerZ + moveZ)) {
                    playerZ += moveZ;
                } else if (!checkCollision(playerX, playerY + 0.5, playerZ + moveZ)) {
                    playerZ += moveZ;
                    playerY += 0.12;
                }
            }

            verticalVelocity -= 0.016;
            if (verticalVelocity < -0.45) verticalVelocity = -0.45;

            double nextY = playerY + verticalVelocity;
            if (!checkCollision(playerX, nextY, playerZ)) {
                playerY = nextY;
            } else {
                if (verticalVelocity < 0) {
                    if (verticalVelocity < -0.34) {
                        int damage = (int) (Math.abs(verticalVelocity) * 34) - 6;
                        if (damage > 0 && selGameMode == 0) {
                            this.hp -= damage;
                            if (this.hp < 0) this.hp = 0;
                            lastChatFeedback = "💥 Obrażenia od upadku: -" + damage + " HP";
                            feedbackTimer = 80;
                        }
                    }
                    verticalVelocity = 0;
                    for (int i = 0; i < 15; i++) {
                        if (checkCollision(playerX, playerY, playerZ)) playerY += 0.02;
                        else break;
                    }
                } else {
                    verticalVelocity = 0;
                }
            }
        }

        private void handleMouseLook() {
            long window = MinecraftClient.getInstance().getWindow().getHandle();
            double[] xPos = new double[1];
            double[] yPos = new double[1];
            GLFW.glfwGetCursorPos(window, xPos, yPos);

            if (lastMouseX == -1 || lastMouseY == -1) {
                lastMouseX = xPos[0];
                lastMouseY = yPos[0];
                return;
            }

            double dx = xPos[0] - lastMouseX;
            double dy = yPos[0] - lastMouseY;

            lastMouseX = xPos[0];
            lastMouseY = yPos[0];

            double sensitivity = ConfigManager.mainConfig.mouseSensitivity * 2.4;

            this.yaw += dx * sensitivity;
            this.pitch += dy * sensitivity;

            if (this.pitch > 82.0) this.pitch = 82.0;
            if (this.pitch < -82.0) this.pitch = -82.0;
        }

        private void handleMobAI(int vx, int vy, int vw, int vh, DrawContext ctx) {
            if (activeMobs.isEmpty()) return;
            double radYaw = Math.toRadians(this.yaw);
            double radPitch = Math.toRadians(this.pitch);

            if (zombieHitCooldown > 0) zombieHitCooldown--;

            for (Mob3D mob : activeMobs) {
                mob.y = getTerrainHeight((int)mob.x, (int)mob.z) + 1.0;

                double dx = mob.x - playerX;
                double dy = mob.y - playerY;
                double dz = mob.z - playerZ;
                double distance = Math.sqrt(dx*dx + dy*dy + dz*dz);

                if (mob.type.equals("Zombie")) {
                    if (distance < 18.0) {
                        mob.x -= (dx / distance) * 0.045;
                        mob.z -= (dz / distance) * 0.045;

                        if (distance < 1.30 && selGameMode == 0) {
                            if (zombieHitCooldown <= 0) {
                                this.hp -= 3;
                                if (this.hp < 0) this.hp = 0;
                                zombieHitCooldown = 38;
                                lastChatFeedback = "🧟 Zombie Cię bije! -3 HP";
                                feedbackTimer = 45;
                            }
                        }
                    }
                }

                if (distance > 0.5 && distance < selRenderDist) {
                    double cosY = Math.cos(-radYaw), sinY = Math.sin(-radYaw);
                    double cosP = Math.cos(-radPitch), sinP = Math.sin(-radPitch);

                    double rx = dx * cosY + dz * sinY;
                    double rz = -dx * sinY + dz * cosY;
                    double ry = -(dy * cosP - rz * sinP);
                    double transZ = dy * sinP + rz * cosP;

                    if (transZ > 0.4) {
                        int screenX = vx + (vw / 2) + (int) ((rx / transZ) * (vw / 1.5));
                        int screenY = vy + (vh / 2) + (int) ((ry / transZ) * (vh / 1.5));

                        int size = (int) (vh / transZ);
                        if (size < 4) size = 4;

                        if (screenX > vx && screenX < vx + vw && screenY > vy && screenY < vy + vh) {
                            ctx.fill(screenX - size / 4, screenY - size / 2, screenX + size / 4, screenY + size / 2, mob.rgbColor);
                        }
                    }
                }
            }
        }

        private void executeInternalCommand(String commandText) {
            String clean = commandText.trim().toLowerCase();
            if (clean.equals("/help")) {
                lastChatFeedback = "Komendy: /heal, /spawn cow, /spawn zombie, /give diamond <ilosc>";
            } else if (clean.equals("/heal")) {
                this.hp = 20;
                lastChatFeedback = "❤️ HP Smartfona uleczone do pełna!";
            } else if (clean.equals("/spawn cow")) {
                double rad = Math.toRadians(this.yaw);
                activeMobs.add(new Mob3D(playerX + Math.sin(rad) * 3.0, playerY, playerZ + Math.cos(rad) * 3.0, "Cow", new Color(130, 85, 50).getRGB()));
                lastChatFeedback = "Zespawnowano Krowę!";
            } else if (clean.equals("/spawn zombie")) {
                double rad = Math.toRadians(this.yaw);
                activeMobs.add(new Mob3D(playerX + Math.sin(rad) * 3.0, playerY, playerZ + Math.cos(rad) * 3.0, "Zombie", new Color(45, 155, 60).getRGB()));
                lastChatFeedback = "Zespawnowano agresywne Zombie!";
            } else if (clean.startsWith("/give diamond")) {
                String[] args = clean.split(" ");
                int count = 1;
                if (args.length >= 3) {
                    try { count = Integer.parseInt(args[2]); } catch (NumberFormatException ignored) {}
                }
                this.diamondsCollected += count;
                this.blockInventory[7] += count;
                lastChatFeedback = "Dodano " + count + "x Diament do EQ!";
            } else {
                lastChatFeedback = "Nieznana komenda. Wpisz /help";
            }
            feedbackTimer = 120;
        }

        @Override
        public boolean charTyped(char chr, int modifiers) {
            if (gameStarted && isChatOpen && chatInput.length() < 28) {
                chatInput += chr;
                return true;
            }
            return super.charTyped(chr, modifiers);
        }

        @Override
        public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
            if (!gameStarted) return super.keyPressed(keyCode, scanCode, modifiers);

            if (keyCode == GLFW.GLFW_KEY_ENTER) {
                if (isChatOpen) {
                    if (!chatInput.isEmpty()) executeInternalCommand(chatInput);
                    chatInput = "";
                    isChatOpen = false;
                    this.lastMouseX = -1;
                    this.lastMouseY = -1;
                } else {
                    isChatOpen = true;
                }
                return true;
            }

            if (isChatOpen) {
                if (keyCode == GLFW.GLFW_KEY_BACKSPACE && !chatInput.isEmpty()) {
                    chatInput = chatInput.substring(0, chatInput.length() - 1);
                }
                if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                    isChatOpen = false;
                    chatInput = "";
                    this.lastMouseX = -1;
                    this.lastMouseY = -1;
                }
                return true;
            }

            if (keyCode == GLFW.GLFW_KEY_SPACE) {
                if (checkCollision(playerX, playerY - 0.05, playerZ)) {
                    verticalVelocity = 0.23;
                }
            }

            if (keyCode >= GLFW.GLFW_KEY_1 && keyCode <= GLFW.GLFW_KEY_9) { activeSlot = keyCode - GLFW.GLFW_KEY_1; }
            if (keyCode == GLFW.GLFW_KEY_0) { activeSlot = 9; }

            if (keyCode == GLFW.GLFW_KEY_T) {
                if (selectedTool.equals("Hand")) selectedTool = "Pickaxe";
                else if (selectedTool.equals("Pickaxe")) selectedTool = "Axe";
                else selectedTool = "Hand";
            }
            return super.keyPressed(keyCode, scanCode, modifiers);
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            // OBSŁUGA KLIKNIĘĆ W MENU PRZEDSTARTOWYM
            if (!gameStarted) {
                double rx = mouseX - ((this.width - 260) / 2.0);
                double ry = mouseY - ((this.height - 220) / 2.0);

                if (rx >= 10 && rx <= 250) {
                    if (ry >= 35 && ry <= 53) { // Tryb Gry
                        selGameMode = 1 - selGameMode;
                    } else if (ry >= 60 && ry <= 78) { // Render Distance
                        if (selRenderDist == 16) selRenderDist = 24;
                        else if (selRenderDist == 24) selRenderDist = 32;
                        else if (selRenderDist == 32) selRenderDist = 40;
                        else if (selRenderDist == 40) selRenderDist = 48;
                        else selRenderDist = 16;
                    } else if (ry >= 85 && ry <= 103) { // Moby
                        selMobs = 1 - selMobs;
                    } else if (ry >= 110 && ry <= 128) { // Rozmiar świata
                        if (selWorldSize == 48) selWorldSize = 80;
                        else if (selWorldSize == 80) selWorldSize = 112;
                        else selWorldSize = 48;
                    } else if (ry >= 135 && ry <= 153) { // Rozdzielczość (od 220 do 400)
                        if (selResW == 220) { selResW = 300; selResH = 200; }
                        else if (selResW == 300) { selResW = 350; selResH = 350; }
                        else if (selResW == 350) { selResW = 400; selResH = 400; }
                        else { selResW = 220; selResH = 160; }
                    } else if (ry >= 175 && ry <= 205) { // START
                        startGame();
                    }
                }
                return true;
            }

            if (isChatOpen) return super.mouseClicked(mouseX, mouseY, button);

            // INTERAKCJA ZE ŚWIATEM 3D (NISZCZENIE/STAWIANIE)
            double radYaw = Math.toRadians(this.yaw);
            double radPitch = Math.toRadians(this.pitch);
            double cosY = Math.cos(radYaw), sinY = Math.sin(radYaw);
            double cosP = Math.cos(radPitch), sinP = Math.sin(radPitch);

            double rdx = cosP * sinY;
            double rdy = -sinP;
            double rdz = cosP * cosY;

            int lastValidX = -1, lastValidY = -1, lastValidZ = -1;
            int targetX = -1, targetY = -1, targetZ = -1;
            boolean hit = false;

            for (double d = 0.2; d < 6.0; d += 0.1) {
                int cx = (int) Math.floor(playerX + rdx * d);
                int cy = (int) Math.floor(playerY + rdy * d);
                int cz = (int) Math.floor(playerZ + rdz * d);

                if (cx >= 0 && cx < W_X && cy >= 0 && cy < W_Y && cz >= 0 && cz < W_Z) {
                    if (worldMatrix[cx][cy][cz] > 0) {
                        targetX = cx; targetY = cy; targetZ = cz;
                        hit = true;
                        break;
                    }
                    lastValidX = cx; lastValidY = cy; lastValidZ = cz;
                }
            }

            if (hit) {
                if (button == 0) {
                    int bId = worldMatrix[targetX][targetY][targetZ];
                    if (bId != 9) {
                        if (bId == 6) diamondsCollected++;
                        if (bId >= 0 && bId < blockInventory.length) {
                            blockInventory[bId]++;
                        }
                        worldMatrix[targetX][targetY][targetZ] = 0;
                    }
                } else if (button == 1) {
                    if (lastValidX != -1 && lastValidY != -1 && lastValidZ != -1) {
                        int blockToPlace = 1;
                        if (ConfigManager.blocksConfig.blocks != null && activeSlot < ConfigManager.blocksConfig.blocks.size()) {
                            blockToPlace = ConfigManager.blocksConfig.blocks.get(activeSlot).id;
                        }

                        if (selGameMode == 1 || blockInventory[blockToPlace] > 0) {
                            worldMatrix[lastValidX][lastValidY][lastValidZ] = (byte) blockToPlace;
                            if (selGameMode == 0) {
                                blockInventory[blockToPlace]--;
                            }
                        } else {
                            lastChatFeedback = "Brak tego bloku! Wykop go najpierw.";
                            feedbackTimer = 50;
                        }
                    }
                }
            }
            return super.mouseClicked(mouseX, mouseY, button);
        }

        @Override
        public void close() {
            long window = MinecraftClient.getInstance().getWindow().getHandle();
            GLFW.glfwSetInputMode(window, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_NORMAL);
            super.close();
        }

        private int fetchBlockColor(int id) {
            if (ConfigManager.blocksConfig.blocks != null) {
                for (GameConfig.MiniBlock mb : ConfigManager.blocksConfig.blocks) {
                    if (mb.id == id) return Color.decode(mb.color).getRGB();
                }
            }
            return 0xFFFFFFFF;
        }

        private int applyDepthShading(int rgbColor, double factor) {
            double brightFactor = factor + 0.32;
            if (brightFactor > 1.0) brightFactor = 1.0;

            int a = (rgbColor >> 24) & 0xFF;
            int r = (int) (((rgbColor >> 16) & 0xFF) * brightFactor);
            int g = (int) (((rgbColor >> 8) & 0xFF) * brightFactor);
            int b = (int) ((rgbColor & 0xFF) * brightFactor);
            return (a << 24) | (r << 16) | (g << 8) | b;
        }
    }
}