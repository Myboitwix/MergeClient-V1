#!/usr/bin/env node
'use strict';

const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { spawnSync } = require('node:child_process');

const ROOT = path.resolve(__dirname, '..');
const MOD_DIR = path.join(ROOT, 'game-mod');
const VARIANT_DIR = path.join(ROOT, 'pvp-mod', 'variants');
const ALL_VERSIONS = Array.from({ length: 11 }, (_, index) => `1.21.${index + 1}`);
const onlyArg = process.argv.find(arg => arg.startsWith('--only='));
const onlyIndex = process.argv.indexOf('--only');
const requested = onlyArg ? onlyArg.slice('--only='.length).split(',')
  : onlyIndex >= 0 ? (process.argv[onlyIndex + 1] || '').split(',') : ALL_VERSIONS;
const VERSIONS = [...new Set(requested.map(v => v.trim()).filter(Boolean))];
if (!VERSIONS.length || VERSIONS.some(v => !ALL_VERSIONS.includes(v))) {
  console.error(`Use --only with one or more of: ${ALL_VERSIONS.join(', ')}`);
  process.exit(2);
}
const FULL_BUILD = VERSIONS.length === ALL_VERSIONS.length;

async function getJson(url) {
  const response = await fetch(url, { headers: { 'User-Agent': 'MergeClient/1.1.14 (multi-version build)' } });
  if (!response.ok) throw new Error(`Metadata request failed (${response.status}): ${url}`);
  return response.json();
}

async function resolveBuildMetadata(minecraftVersion) {
  const [yarnVersions, loaderVersions, apiVersions] = await Promise.all([
    getJson(`https://meta.fabricmc.net/v2/versions/yarn/${minecraftVersion}`),
    getJson(`https://meta.fabricmc.net/v2/versions/loader/${minecraftVersion}`),
    getJson(`https://api.modrinth.com/v2/project/fabric-api/version?game_versions=${encodeURIComponent(JSON.stringify([minecraftVersion]))}&loaders=${encodeURIComponent(JSON.stringify(['fabric']))}`)
  ]);

  const yarn = yarnVersions.find(item => item.stable !== false) || yarnVersions[0];
  const loaderEntry = loaderVersions.find(item => item.loader?.stable) || loaderVersions[0];
  const api = apiVersions.find(item => item.version_type === 'release') || apiVersions[0];
  if (!yarn?.version) throw new Error(`Fabric has no Yarn mapping build listed for Minecraft ${minecraftVersion}.`);
  if (!loaderEntry?.loader?.version) throw new Error(`Fabric has no loader build listed for Minecraft ${minecraftVersion}.`);
  if (!api?.version_number) throw new Error(`Fabric API has no release listed for Minecraft ${minecraftVersion}.`);

  return {
    minecraftVersion,
    yarnVersion: yarn.version,
    loaderVersion: loaderEntry.loader.version,
    fabricApiVersion: api.version_number
  };
}

function runGradle(metadata, compatibilityJavaDir) {
  const args = [
    '--no-daemon', '--stacktrace',
    `-Pminecraft_version=${metadata.minecraftVersion}`,
    `-Pyarn_version=${metadata.yarnVersion}`,
    `-Pfabric_loader_version=${metadata.loaderVersion}`,
    `-Pfabric_api_version=${metadata.fabricApiVersion}`,
    '-Pmod_version=1.1.14',
    ...(compatibilityJavaDir ? [`-Pcompat_java_dir=${compatibilityJavaDir}`] : []),
    'clean',
    'build'
  ];
  const command = process.platform === 'win32' ? 'gradlew.bat' : './gradlew';
  const result = spawnSync(command, args, { cwd: MOD_DIR, stdio: 'inherit', shell: process.platform === 'win32' });
  if (result.error) throw result.error;
  if (result.status !== 0) throw new Error(`Gradle failed for Minecraft ${metadata.minecraftVersion} (exit ${result.status}).`);
}

function patch211Sources(version) {
  const sourceRoot = path.join(MOD_DIR, 'src', 'main', 'java');
  const tempRoot = fs.mkdtempSync(path.join(os.tmpdir(), `mergeclient-${version}-java-`));
  const javaRoot = path.join(tempRoot, 'java');
  fs.cpSync(sourceRoot, javaRoot, { recursive: true });

  const file = 'com/mergeclient/pvp/RenderCompat.java';
  const full = path.join(javaRoot, file);
  const source = fs.readFileSync(full, 'utf8').replace(/\r\n/g, '\n');
  const search = '        context.drawSpriteStretched(RenderLayer::getGuiTextured, sprite, x, y, width, height);';
  const replacement = '        context.drawSprite(x, y, 0, width, height, sprite);';
  if (source.split(search).length - 1 !== 1) {
    fs.rmSync(tempRoot, { recursive: true, force: true });
    throw new Error(`${version} compatibility patch expected one sprite draw call in RenderCompat.java`);
  }
  fs.writeFileSync(full, source.replace(search, replacement), 'utf8');

  return {
    javaDir: javaRoot,
    cleanup: () => fs.rmSync(tempRoot, { recursive: true, force: true })
  };
}

function patch2111Sources(version) {
  const sourceRoot = path.join(MOD_DIR, 'src', 'main', 'java', 'com', 'mergeclient', 'pvp');
  const tempRoot = fs.mkdtempSync(path.join(os.tmpdir(), `mergeclient-${version}-java-`));
  const javaRoot = path.join(tempRoot, 'java', 'com', 'mergeclient', 'pvp');
  fs.cpSync(path.dirname(path.dirname(path.dirname(sourceRoot))), path.join(tempRoot, 'java'), { recursive: true });
  const replace = (source, search, replacement, file, expected = 1) => {
    const count = source.split(search).length - 1;
    if (count !== expected) {
      throw new Error(`${version} compatibility patch expected ${expected} match(es) in ${file}, found ${count}`);
    }
    return source.split(search).join(replacement);
  };
  const edit = (file, transform) => {
    const full = path.join(javaRoot, file);
    const original = fs.readFileSync(full, 'utf8').replace(/\r\n/g, '\n');
    const changed = transform(original);
    fs.writeFileSync(full, changed, 'utf8');
  };

  try {
    const copy = (source, search, replacement, file, expected = 1) => replace(source, search, replacement, file, expected);

    const gpuPoolApi = version !== '1.21.11';
    const postFxClass = gpuPoolApi ? 'PostFx216' : 'PostFx2111';
    let postFxSource = fs.readFileSync(
      path.join(ROOT, 'compatibility', '1.21.11', 'java', 'com', 'mergeclient', 'pvp', 'PostFx2111.java'),
      'utf8'
    ).replace(/\r\n/g, '\n');
    if (gpuPoolApi) {
      postFxSource = copy(postFxSource, 'PostFx2111', postFxClass, 'PostFx216.java', 2);
      postFxSource = copy(postFxSource, 'import net.minecraft.client.util.memory.ObjectPool;',
        'import net.minecraft.client.util.ObjectAllocator;', 'PostFx216.java');
      postFxSource = copy(postFxSource, 'apply(ObjectPool frameAllocator)',
        'apply(ObjectAllocator frameAllocator)', 'PostFx216.java');
      postFxSource = copy(postFxSource, 'Minecraft 1.21.11', `Minecraft ${version}`, 'PostFx216.java');
    }
    fs.writeFileSync(path.join(javaRoot, `${postFxClass}.java`), postFxSource, 'utf8');

    edit('Gfx.java', source =>
      copy(
        copy(source, 'import net.minecraft.text.Style;', 'import net.minecraft.text.Style;\nimport net.minecraft.text.StyleSpriteSource;', 'Gfx.java'),
        'Style.EMPTY.withFont(Identifier.of(MergeClientPvP.MOD_ID, family + "_" + scale()))',
        'Style.EMPTY.withFont(new StyleSpriteSource.Font(Identifier.of(MergeClientPvP.MOD_ID, family + "_" + scale())))',
        'Gfx.java'));

    edit('RenderCompat.java', source =>
      copy(
        copy(source, 'import net.minecraft.client.render.RenderLayer;',
          'import net.minecraft.client.gl.RenderPipelines;', 'RenderCompat.java'),
        'context.drawSpriteStretched(RenderLayer::getGuiTextured, sprite, x, y, width, height);',
        'context.drawSpriteStretched(RenderPipelines.GUI_TEXTURED, sprite, x, y, width, height);',
        'RenderCompat.java'));

    edit('MergeClientPvP.java', source =>
      copy(
        copy(source, 'import net.minecraft.client.util.InputUtil;', 'import net.minecraft.client.util.InputUtil;\nimport net.minecraft.util.Identifier;', 'MergeClientPvP.java'),
        '"category.mergeclient.controls"',
        'KeyBinding.Category.create(Identifier.of(MOD_ID, "controls"))',
        'MergeClientPvP.java',
        4));

    edit(path.join('mixin', 'MouseMixin.java'), source => {
      const file = 'mixin/MouseMixin.java';
      source = copy(source, 'import net.minecraft.client.Mouse;',
        'import net.minecraft.client.Mouse;\nimport net.minecraft.client.input.MouseInput;', file);
      source = copy(source,
        'private void mergeclient$trackMouseClicks(long window, int button, int action, int modifiers, CallbackInfo ci) {',
        'private void mergeclient$trackMouseClicks(long window, MouseInput input, int action, CallbackInfo ci) {', file);
      source = copy(source, 'if (button == GLFW.GLFW_MOUSE_BUTTON_1)',
        'if (input.button() == GLFW.GLFW_MOUSE_BUTTON_1)', file);
      return copy(source, 'else if (button == GLFW.GLFW_MOUSE_BUTTON_2)',
        'else if (input.button() == GLFW.GLFW_MOUSE_BUTTON_2)', file);
    });

    edit('HudEditorScreen.java', source => {
      const file = 'HudEditorScreen.java';
      source = copy(source, 'import net.minecraft.client.gui.DrawContext;', 'import net.minecraft.client.gui.DrawContext;\nimport net.minecraft.client.gui.Click;', file);
      source = copy(source,
        'c.drawBorder(e.x() - 1, e.y() - 1, PvPHud.renderedWidth(e) + 2, PvPHud.renderedHeight(e) + 2,',
        'RenderCompat.drawBorder(c, e.x() - 1, e.y() - 1, PvPHud.renderedWidth(e) + 2, PvPHud.renderedHeight(e) + 2,',
        file);
      source = copy(source, 'c.drawBorder(selectedElement.x() - 2, selectedElement.y() - 2,',
        'RenderCompat.drawBorder(c, selectedElement.x() - 2, selectedElement.y() - 2,', file);
      source = copy(source, 'public boolean mouseClicked(double mx, double my, int button) {',
        'public boolean mouseClicked(Click click, boolean doubled) {\n        double mx = click.x(), my = click.y();\n        int button = click.button();', file);
      source = copy(source, 'return super.mouseClicked(mx, my, button);', 'return super.mouseClicked(click, doubled);', file);
      source = copy(source, 'public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {',
        'public boolean mouseDragged(Click click, double dx, double dy) {\n        double mx = click.x() + dx, my = click.y() + dy;\n        int button = click.button();', file);
      source = copy(source, 'return super.mouseDragged(mx, my, button, dx, dy);', 'return super.mouseDragged(click, dx, dy);', file);
      source = copy(source, 'public boolean mouseReleased(double mx, double my, int button) {', 'public boolean mouseReleased(Click click) {', file);
      return copy(source, 'return super.mouseReleased(mx, my, button);', 'return super.mouseReleased(click);', file);
    });

    edit('MergeMenuScreen.java', source => {
      const file = 'MergeMenuScreen.java';
      source = copy(source, 'import net.minecraft.client.gui.DrawContext;', 'import net.minecraft.client.gui.DrawContext;\nimport net.minecraft.client.gui.Click;', file);
      source = copy(source, 'public boolean mouseClicked(double mx, double my, int button) {',
        'public boolean mouseClicked(Click click, boolean doubled) {\n        double mx = click.x(), my = click.y();\n        int button = click.button();', file);
      source = copy(source, 'setFocused(null);\n        return super.mouseClicked(mx, my, button);',
        'setFocused(null);\n        return super.mouseClicked(new Click(mx, my, click.buttonInfo()), doubled);', file);
      source = copy(source, 'public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {',
        'public boolean mouseDragged(Click click, double dx, double dy) {\n        double mx = toUiX(click.x()), my = toUiY(click.y());\n        dx /= menuScale();\n        dy /= menuScale();\n        int button = click.button();', file);
      source = copy(source, 'return super.mouseDragged(mx, my, button, dx, dy);',
        'return super.mouseDragged(new Click(mx, my, click.buttonInfo()), dx, dy);', file);
      source = copy(source, 'public boolean mouseReleased(double mx, double my, int button) {',
        'public boolean mouseReleased(Click click) {\n        double mx = click.x(), my = click.y();\n        int button = click.button();', file);
      return copy(source, 'boolean consumed = super.mouseReleased(mx, my, button);',
        'boolean consumed = super.mouseReleased(new Click(mx, my, click.buttonInfo()));', file);
    });

    edit('PvPHud.java', source => {
      const file = 'PvPHud.java';
      source = copy(source, 'import net.minecraft.client.MinecraftClient;',
        'import net.minecraft.client.MinecraftClient;\nimport net.minecraft.client.gl.RenderPipelines;\nimport net.minecraft.client.gui.hud.InGameHud;', file);
      source = copy(source,
        'var sprite = mc.getStatusEffectSpriteManager().getSprite(e.type());\n        RenderCompat.drawSprite(draw, sprite, x + 4, y + 3, 18, 18);',
        'draw.drawTexture(RenderPipelines.GUI_TEXTURED, InGameHud.getEffectTexture(e.type()), x + 4, y + 3, 0f, 0f, 18, 18, 18, 18);',
        file);
      return version === '1.21.11'
        ? copy(source, 'cam.getPos()', 'cam.getCameraPos()', file, 2)
        : source;
    });

    edit(path.join('mixin', 'GameRendererMixin.java'), source => {
      const file = 'mixin/GameRendererMixin.java';
      const allocatorType = gpuPoolApi ? 'Pool' : 'ObjectPool';
      const allocatorImport = gpuPoolApi ? 'net.minecraft.client.util.Pool' : 'net.minecraft.client.util.memory.ObjectPool';
      source = copy(source, 'import com.mergeclient.pvp.PostFx;',
        `import com.mergeclient.pvp.${postFxClass};\nimport ${allocatorImport};\nimport org.spongepowered.asm.mixin.Final;\nimport org.spongepowered.asm.mixin.Shadow;`, file);
      source = copy(source, 'public class GameRendererMixin {',
        `public class GameRendererMixin {\n    @Shadow @Final private ${allocatorType} pool;`, file);
      return copy(source, 'PostFx.apply();', `${postFxClass}.apply(pool);`, file);
    });
  } catch (error) {
    fs.rmSync(tempRoot, { recursive: true, force: true });
    throw error;
  }

  return {
    javaDir: path.join(tempRoot, 'java'),
    cleanup: () => fs.rmSync(tempRoot, { recursive: true, force: true })
  };
}

function patch216Sources(version) {
  const sourceRoot = path.join(MOD_DIR, 'src', 'main', 'java', 'com', 'mergeclient', 'pvp');
  const tempRoot = fs.mkdtempSync(path.join(os.tmpdir(), `mergeclient-${version}-java-`));
  const javaRoot = path.join(tempRoot, 'java', 'com', 'mergeclient', 'pvp');
  fs.cpSync(path.dirname(path.dirname(path.dirname(sourceRoot))), path.join(tempRoot, 'java'), { recursive: true });

  const replace = (source, search, replacement, file, expected = 1) => {
    const count = source.split(search).length - 1;
    if (count !== expected) {
      throw new Error(`${version} compatibility patch expected ${expected} match(es) in ${file}, found ${count}`);
    }
    return source.split(search).join(replacement);
  };
  const edit = (file, transform) => {
    const full = path.join(javaRoot, file);
    const original = fs.readFileSync(full, 'utf8').replace(/\r\n/g, '\n');
    fs.writeFileSync(full, transform(original), 'utf8');
  };

  try {
    const file = 'PostFx216.java';
    let postFx = fs.readFileSync(
      path.join(ROOT, 'compatibility', '1.21.11', 'java', 'com', 'mergeclient', 'pvp', 'PostFx2111.java'),
      'utf8'
    ).replace(/\r\n/g, '\n');
    postFx = replace(postFx, 'PostFx2111', 'PostFx216', file, 2);
    postFx = replace(postFx, 'import net.minecraft.client.util.memory.ObjectPool;',
      'import net.minecraft.client.util.ObjectAllocator;', file);
    postFx = replace(postFx, 'apply(ObjectPool frameAllocator)', 'apply(ObjectAllocator frameAllocator)', file);
    postFx = replace(postFx, 'Minecraft 1.21.11', `Minecraft ${version}`, file);
    fs.writeFileSync(path.join(javaRoot, file), postFx, 'utf8');

    edit('PvPHud.java', source => {
      source = replace(source, 'import net.minecraft.client.MinecraftClient;',
        'import net.minecraft.client.MinecraftClient;\nimport net.minecraft.client.gl.RenderPipelines;\nimport net.minecraft.client.gui.hud.InGameHud;',
        'PvPHud.java');
      return replace(source,
        'var sprite = mc.getStatusEffectSpriteManager().getSprite(e.type());\n        RenderCompat.drawSprite(draw, sprite, x + 4, y + 3, 18, 18);',
        'draw.drawTexture(RenderPipelines.GUI_TEXTURED, InGameHud.getEffectTexture(e.type()), x + 4, y + 3, 0f, 0f, 18, 18, 18, 18);',
        'PvPHud.java');
    });

    edit('RenderCompat.java', source =>
      replace(
        replace(source, 'import net.minecraft.client.render.RenderLayer;',
          'import net.minecraft.client.gl.RenderPipelines;', 'RenderCompat.java'),
        'context.drawSpriteStretched(RenderLayer::getGuiTextured, sprite, x, y, width, height);',
        'context.drawSpriteStretched(RenderPipelines.GUI_TEXTURED, sprite, x, y, width, height);',
        'RenderCompat.java'));

    edit(path.join('mixin', 'GameRendererMixin.java'), source => {
      const mixinFile = 'mixin/GameRendererMixin.java';
      source = replace(source, 'import com.mergeclient.pvp.PostFx;',
        'import com.mergeclient.pvp.PostFx216;\nimport net.minecraft.client.util.Pool;\nimport org.spongepowered.asm.mixin.Final;\nimport org.spongepowered.asm.mixin.Shadow;',
        mixinFile);
      source = replace(source, 'public class GameRendererMixin {',
        'public class GameRendererMixin {\n    @Shadow @Final private Pool pool;', mixinFile);
      return replace(source, 'PostFx.apply();', 'PostFx216.apply(pool);', mixinFile);
    });
  } catch (error) {
    fs.rmSync(tempRoot, { recursive: true, force: true });
    throw error;
  }

  return {
    javaDir: path.join(tempRoot, 'java'),
    cleanup: () => fs.rmSync(tempRoot, { recursive: true, force: true })
  };
}

function verifyBuiltJar(jarPath, metadata) {
  const inspectionDir = fs.mkdtempSync(path.join(os.tmpdir(), 'mergeclient-jar-check-'));
  try {
    const extracted = spawnSync('jar', ['--extract', '--file', jarPath, '--dir', inspectionDir], { encoding: 'utf8' });
    if (extracted.error) throw extracted.error;
    if (extracted.status !== 0) {
      throw new Error(`Could not inspect built JAR: ${extracted.stderr || extracted.stdout || extracted.status}`);
    }

    const descriptorPath = path.join(inspectionDir, 'fabric.mod.json');
    if (!fs.existsSync(descriptorPath)) throw new Error('Built JAR is missing fabric.mod.json');
    const descriptor = JSON.parse(fs.readFileSync(descriptorPath, 'utf8'));
    if (descriptor.id !== 'mergeclient_pvp') throw new Error(`Unexpected mod id in JAR: ${descriptor.id}`);
    if (descriptor.version !== '1.1.14') throw new Error(`Unexpected mod version in JAR: ${descriptor.version}`);
    if (descriptor.depends?.minecraft !== metadata.minecraftVersion) {
      throw new Error(`JAR Minecraft dependency is ${descriptor.depends?.minecraft}; expected ${metadata.minecraftVersion}`);
    }
    if (descriptor.depends?.fabricloader !== `>=${metadata.loaderVersion}`) {
      throw new Error(`JAR Fabric Loader dependency is ${descriptor.depends?.fabricloader}; expected >=${metadata.loaderVersion}`);
    }
    if (descriptor.depends?.java !== '>=21' || !descriptor.depends?.['fabric-api']) {
      throw new Error('JAR is missing its Java or Fabric API dependency declaration');
    }
    if (['1.21.6', '1.21.7', '1.21.8', '1.21.9', '1.21.10', '1.21.11'].includes(metadata.minecraftVersion)
      && !fs.existsSync(path.join(inspectionDir, 'assets', 'mergeclient_pvp', 'shaders', 'post', 'motion_blur.fsh'))) {
      throw new Error(`Minecraft ${metadata.minecraftVersion} JAR is missing its GPU-backed motion-blur shader`);
    }

    const mixinConfigs = (descriptor.mixins || []).map(item => typeof item === 'string' ? item : item.config);
    if (!mixinConfigs.includes('mergeclient-pvp.mixins.json')) {
      throw new Error('JAR does not declare mergeclient-pvp.mixins.json');
    }
    for (const configName of mixinConfigs) {
      const configPath = path.resolve(inspectionDir, configName);
      if (!configPath.startsWith(`${path.resolve(inspectionDir)}${path.sep}`) || !fs.existsSync(configPath)) {
        throw new Error(`JAR is missing declared mixin config: ${configName}`);
      }
      const config = JSON.parse(fs.readFileSync(configPath, 'utf8'));
      if (config.required !== true || !Array.isArray(config.client)) {
        throw new Error(`Invalid required/client mixin configuration: ${configName}`);
      }
      const packagePath = String(config.package || '').replaceAll('.', '/');
      for (const mixin of config.client) {
        const classPath = path.join(inspectionDir, packagePath, `${mixin}.class`);
        if (!fs.existsSync(classPath)) throw new Error(`Declared client mixin class is missing: ${mixin}`);
      }
    }

    const classes = [];
    const collectClasses = directory => {
      for (const entry of fs.readdirSync(directory, { withFileTypes: true })) {
        const entryPath = path.join(directory, entry.name);
        if (entry.isDirectory()) collectClasses(entryPath);
        else if (entry.isFile() && entry.name.endsWith('.class')) classes.push(entryPath);
      }
    };
    collectClasses(inspectionDir);
    if (classes.length === 0) throw new Error('Built JAR contains no Java classes');
    for (const classPath of classes) {
      const header = Buffer.alloc(8);
      const fd = fs.openSync(classPath, 'r');
      try {
        if (fs.readSync(fd, header, 0, header.length, 0) !== header.length || header.readUInt32BE(0) !== 0xCAFEBABE) {
          throw new Error(`Invalid class file in built JAR: ${path.relative(inspectionDir, classPath)}`);
        }
      } finally {
        fs.closeSync(fd);
      }
      if (header.readUInt16BE(6) !== 65) {
        throw new Error(`Expected Java 21 bytecode in ${path.relative(inspectionDir, classPath)}, found class version ${header.readUInt16BE(6)}`);
      }
    }
    console.log(`Verified ${metadata.minecraftVersion} JAR metadata, mixins, and Java 21 bytecode (${classes.length} classes).`);
  } finally {
    fs.rmSync(inspectionDir, { recursive: true, force: true });
  }
}

async function main() {
  fs.mkdirSync(VARIANT_DIR, { recursive: true });
  const failures = [];
  const successful = [];
  for (const version of VERSIONS) {
    console.log(`\n=== MergeClient PvP build for Minecraft ${version} ===`);
    let compatibilitySources = null;
    try {
      const metadata = await resolveBuildMetadata(version);
      console.log(`Yarn ${metadata.yarnVersion} · Loader ${metadata.loaderVersion} · Fabric API ${metadata.fabricApiVersion}`);
      if (version === '1.21.1') {
        console.log('Applying isolated Minecraft 1.21.1 sprite API compatibility layer...');
        compatibilitySources = patch211Sources(version);
      } else if (['1.21.9', '1.21.10', '1.21.11'].includes(version)) {
        console.log(`Applying isolated Minecraft ${version} source compatibility layer...`);
        compatibilitySources = patch2111Sources(version);
      } else if (['1.21.6', '1.21.7', '1.21.8'].includes(version)) {
        console.log(`Applying isolated Minecraft ${version} source compatibility layer...`);
        compatibilitySources = patch216Sources(version);
      }
      runGradle(metadata, compatibilitySources?.javaDir);
      const builtJar = path.join(MOD_DIR, 'build', 'libs', `mergeclient-pvp-${version}-1.1.14.jar`);
      if (!fs.existsSync(builtJar) || fs.statSync(builtJar).size < 1024) {
        throw new Error(`Expected build output is missing or unexpectedly small: ${builtJar}`);
      }
      const destination = path.join(VARIANT_DIR, `fabric-${version}.jar`);
      const stagingDir = fs.mkdtempSync(path.join(VARIANT_DIR, `.staging-${version}-`));
      try {
        const staged = path.join(stagingDir, `fabric-${version}.jar`);
        fs.copyFileSync(builtJar, staged);
        verifyBuiltJar(staged, metadata);
        fs.renameSync(staged, destination);
      } finally {
        fs.rmSync(stagingDir, { recursive: true, force: true });
      }
      successful.push(version);
      console.log(`BUILT ${path.relative(ROOT, destination)}`);
    } catch (error) {
      failures.push({ version, error: error.message });
      console.error(`FAILED ${version}: ${error.message}`);
    } finally {
      compatibilitySources?.cleanup();
    }
  }

  const allSucceeded = failures.length === 0 && successful.length === VERSIONS.length;

  const manifestPath = path.join(ROOT, 'compatibility', 'targets.json');
  const manifest = JSON.parse(fs.readFileSync(manifestPath, 'utf8'));
  const existing = new Set(manifest.availableBuilds || []);
  for (const version of successful) {
    existing.add(`fabric-${version}`);
    const entry = manifest.targets.find(item => item.id === `fabric-${version}`);
    if (entry) entry.status = 'built';
  }
  manifest.availableBuilds = [...existing].sort((a, b) => a.localeCompare(b, undefined, { numeric: true }));
  fs.writeFileSync(manifestPath, JSON.stringify(manifest, null, 2) + '\n');
  fs.writeFileSync(path.join(ROOT, 'compatibility', 'build-results.json'), JSON.stringify({
    builtAt: new Date().toISOString(),
    successful: successful,
    failed: failures,
    requested: VERSIONS,
    fullBuild: FULL_BUILD,
    packageable: ALL_VERSIONS.every(version => fs.existsSync(path.join(VARIANT_DIR, `fabric-${version}.jar`)))
  }, null, 2) + '\n');

  console.log(`\nBuilt ${successful.length}/${VERSIONS.length} requested 1.21.x PvP variants.`);
  if (!allSucceeded) {
    console.error('Some requested variants failed. Successfully built variants were saved; existing other variants were preserved.');
    process.exitCode = 1;
  }
}

if (require.main === module) {
  main().catch(error => {
    console.error(error.stack || error.message);
    process.exitCode = 1;
  });
}

module.exports = { patch2111Sources };
