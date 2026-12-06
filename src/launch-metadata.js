'use strict';

const VANILLA_CLIENT_MAIN_CLASS = 'net.minecraft.client.main.Main';

function isVanillaMetadata(metadata, minecraftVersion) {
  return Boolean(
    metadata &&
    metadata.id === minecraftVersion &&
    metadata.mainClass === VANILLA_CLIENT_MAIN_CLASS &&
    metadata.downloads?.client?.url &&
    Array.isArray(metadata.libraries)
  );
}

function mergeFabricMetadata(vanillaJson, fabricJson, fabricProfile) {
  if (!vanillaJson || !fabricJson) throw new Error('Both vanilla and Fabric version metadata are required.');
  if (!fabricJson.mainClass || !String(fabricJson.mainClass).startsWith('net.fabricmc.')) {
    throw new Error(`Fabric profile ${fabricProfile} has an invalid mainClass.`);
  }

  const vanillaArgs = vanillaJson.arguments || {};
  const fabricArgs = fabricJson.arguments || {};
  const mergedArguments = {
    ...vanillaArgs,
    ...fabricArgs,
    game: [...(vanillaArgs.game || []), ...(fabricArgs.game || [])],
    jvm: [...(vanillaArgs.jvm || []), ...(fabricArgs.jvm || [])]
  };
  const libraryMap = new Map();
  for (const library of [...(vanillaJson.libraries || []), ...(fabricJson.libraries || [])]) {
    libraryMap.set(`${library.name || ''}|${library.url || ''}`, library);
  }

  const merged = {
    ...vanillaJson,
    ...fabricJson,
    id: fabricProfile,
    downloads: vanillaJson.downloads,
    assetIndex: vanillaJson.assetIndex,
    assets: vanillaJson.assets,
    libraries: [...libraryMap.values()],
    arguments: mergedArguments,
    minecraftArguments: fabricJson.minecraftArguments || vanillaJson.minecraftArguments,
    logging: fabricJson.logging || vanillaJson.logging,
    mainClass: fabricJson.mainClass
  };
  delete merged.inheritsFrom;
  return merged;
}

module.exports = { VANILLA_CLIENT_MAIN_CLASS, isVanillaMetadata, mergeFabricMetadata };
