const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_creator_123";
const BOB_UID = "bob_player_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validEmbeddedAddon(authorId, now = new Date(Date.now() - 2000)) {
  return {
    authorId,
    authorName: "AliceVoxel",
    title: "Espadas de Amatista",
    tagline: "Añade 4 espadas mágicas con habilidades especiales",
    description: "Un addon ligero de supervivencia con recetas equilibradas y partículas de amatista.",
    category: "SURVIVAL",
    formatExtension: ".mcpack",
    bedrockVersion: "1.21.50+",
    fileName: "espadas_amatista.mcpack",
    fileSizeBytes: 24576,
    coverKey: "creatures",
    storageMode: "embedded",
    packageBase64: "UEsDBBQAAAAIAAAAAAAAAAAAAAAAAAAAAAA=",
    manifestUuid: "550e8400-e29b-41d4-a716-446655440000",
    downloadCount: 0,
    visibility: "public",
    createdAt: now,
    updatedAt: now,
  };
}

function validUrlAddon(authorId, now = new Date(Date.now() - 2000)) {
  return {
    authorId,
    authorName: "AliceVoxel",
    title: "Islas Flotantes HD",
    tagline: "Mundo épico con portales y aldeas en las nubes",
    description: "Explora 10 islas suspendidas con biomas personalizados y cofres ocultos.",
    category: "WORLDS",
    formatExtension: ".mcworld",
    bedrockVersion: "1.21.0+",
    fileName: "islas_flotantes.mcworld",
    fileSizeBytes: 14800000,
    coverKey: "hero_world",
    storageMode: "url",
    downloadUrl: "https://example.com/downloads/islas_flotantes.mcworld",
    downloadCount: 0,
    visibility: "public",
    createdAt: now,
    updatedAt: now,
  };
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users cannot read or write profiles or community addons", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("community_addons").where("visibility", "==", "public").get()
  );
  await assertFails(
    unauthDb.collection("community_addons").doc("addon_1").set(validEmbeddedAddon(ALICE_UID))
  );
});

test("User profile enforces strict PII isolation and schema validation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "AliceVoxel",
      email: "alice@example.com",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Owner can read and partially update own profile
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice Pro",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Another user cannot read or modify Alice's private PII profile
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Shadow field injection is rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      role: "admin",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Creator can publish embedded and URL addons, edit metadata, and delete own addon", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("community_addons").doc("addon_emb_1").set(validEmbeddedAddon(ALICE_UID))
  );
  await assertSucceeds(
    aliceDb.collection("community_addons").doc("addon_url_1").set(validUrlAddon(ALICE_UID))
  );

  // Author edits metadata while keeping createdAt and downloadCount unchanged
  await assertSucceeds(
    aliceDb.collection("community_addons").doc("addon_emb_1").update({
      title: "Espadas de Amatista v2",
      tagline: "Ahora con 6 espadas y escudo cristalino",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Author cannot mutate createdAt
  await assertFails(
    aliceDb.collection("community_addons").doc("addon_emb_1").update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Author can delete own addon
  await assertSucceeds(aliceDb.collection("community_addons").doc("addon_url_1").delete());
});

test("Community member can download (+1 count) but cannot hijack, edit, or delete another author's addon", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("community_addons").doc("addon_shared_1").set(validEmbeddedAddon(ALICE_UID))
  );

  // Bob can get public addon and increment downloadCount by strictly +1
  await assertSucceeds(bobDb.collection("community_addons").doc("addon_shared_1").get());
  await assertSucceeds(
    bobDb.collection("community_addons").doc("addon_shared_1").update({
      downloadCount: 1,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Bob cannot jump downloadCount by +10
  await assertFails(
    bobDb.collection("community_addons").doc("addon_shared_1").update({
      downloadCount: 11,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Bob cannot edit title or delete Alice's addon
  await assertFails(
    bobDb.collection("community_addons").doc("addon_shared_1").update({
      title: "Robado por Bob",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(bobDb.collection("community_addons").doc("addon_shared_1").delete());
});

test("Security bounds block identity spoofing, ghost fields, @DocumentId id key, bad URLs, and future timestamps", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Spoofing another authorId
  await assertFails(
    aliceDb.collection("community_addons").doc("spoof_1").set(validEmbeddedAddon(BOB_UID))
  );

  // Spoofing non-zero initial downloadCount
  const spoofCount = validEmbeddedAddon(ALICE_UID);
  spoofCount.downloadCount = 999;
  await assertFails(aliceDb.collection("community_addons").doc("spoof_2").set(spoofCount));

  // Including @DocumentId "id" key in payload
  const withId = validEmbeddedAddon(ALICE_UID);
  withId.id = "spoof_3";
  await assertFails(aliceDb.collection("community_addons").doc("spoof_3").set(withId));

  // Ghost field injection
  const ghost = validEmbeddedAddon(ALICE_UID);
  ghost.isVerified = true;
  await assertFails(aliceDb.collection("community_addons").doc("spoof_4").set(ghost));

  // Non-HTTPS URL rejected
  const insecureUrl = validUrlAddon(ALICE_UID);
  insecureUrl.downloadUrl = "http://insecure.example.com/world.mcworld";
  await assertFails(aliceDb.collection("community_addons").doc("spoof_5").set(insecureUrl));

  // Future timestamp rejected
  const futureTime = validEmbeddedAddon(ALICE_UID, new Date(Date.now() + 60000));
  await assertFails(aliceDb.collection("community_addons").doc("spoof_6").set(futureTime));
});

test("Rules-aligned list queries succeed and unfiltered list queries fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("community_addons").doc("pub_1").set(validEmbeddedAddon(ALICE_UID))
  );

  // Aligned public feed query succeeds
  await assertSucceeds(
    bobDb.collection("community_addons").where("visibility", "==", "public").get()
  );

  // Aligned author's own addons query succeeds
  await assertSucceeds(
    aliceDb.collection("community_addons").where("authorId", "==", ALICE_UID).get()
  );

  // Unfiltered collection list query MUST be rejected by rules
  await assertFails(bobDb.collection("community_addons").get());
});

test("Custom coverImageBase64 and screenshotBase64List enforce strict count and size bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const sampleImg = "/9j/4AAQSkZJRgABAQAAAQABAAD/2wBDAAgGBgcGBQgHBwcJCQgK";

  // Valid upload with custom cover photo + 6 preview images
  const withPhotos = validUrlAddon(ALICE_UID);
  withPhotos.coverImageBase64 = sampleImg;
  withPhotos.screenshotBase64List = [
    sampleImg, sampleImg, sampleImg, sampleImg, sampleImg, sampleImg,
  ];
  await assertSucceeds(
    aliceDb.collection("community_addons").doc("addon_photos_ok").set(withPhotos)
  );

  // Author can update photos on own addon
  await assertSucceeds(
    aliceDb.collection("community_addons").doc("addon_photos_ok").update({
      coverImageBase64: sampleImg + "AA==",
      screenshotBase64List: [sampleImg],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject more than 6 screenshots
  const tooManyShots = validUrlAddon(ALICE_UID);
  tooManyShots.screenshotBase64List = [
    sampleImg, sampleImg, sampleImg, sampleImg, sampleImg, sampleImg, sampleImg,
  ];
  await assertFails(
    aliceDb.collection("community_addons").doc("addon_photos_7").set(tooManyShots)
  );

  // Reject non-string screenshot entry
  const badShotType = validUrlAddon(ALICE_UID);
  badShotType.screenshotBase64List = [sampleImg, 12345];
  await assertFails(
    aliceDb.collection("community_addons").doc("addon_photos_badtype").set(badShotType)
  );

  // Reject oversized coverImageBase64 (> 110000 chars)
  const hugeCover = validUrlAddon(ALICE_UID);
  hugeCover.coverImageBase64 = "A".repeat(110005);
  await assertFails(
    aliceDb.collection("community_addons").doc("addon_photos_huge").set(hugeCover)
  );
});

test("Chunked Bedrock addons allow author chunk uploads, public downloads, and block spoofing or cross-user delete", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  // Alice uploads 2 chunks first, then commits parent chunked addon
  await assertSucceeds(
    aliceDb.collection("community_addons").doc("chunked_1").collection("chunks").doc("0").set({
      authorId: ALICE_UID,
      visibility: "public",
      chunkIndex: 0,
      dataBase64: "UEsDBBQAAAAIAAAAAAAAAAAAAAAAAAAAAAA=",
      createdAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("community_addons").doc("chunked_1").collection("chunks").doc("1").set({
      authorId: ALICE_UID,
      visibility: "public",
      chunkIndex: 1,
      dataBase64: "AAAAAAAAAAAAAAAAAAAAAA==",
      createdAt: now,
    })
  );

  const chunkedParent = {
    authorId: ALICE_UID,
    authorName: "AliceVoxel",
    title: "Dragones Bedrock 3D",
    tagline: "Addon completo con modelos 3D",
    description: "Incluye pack de comportamiento y texturas HD para Minecraft Bedrock.",
    category: "CREATURES",
    formatExtension: ".mcaddon",
    bedrockVersion: "1.21.50+",
    fileName: "dragones_3d.mcaddon",
    fileSizeBytes: 2450000,
    coverKey: "creatures",
    storageMode: "chunked",
    chunkCount: 2,
    downloadCount: 0,
    visibility: "public",
    createdAt: now,
    updatedAt: now,
  };
  await assertSucceeds(
    aliceDb.collection("community_addons").doc("chunked_1").set(chunkedParent)
  );

  // Bob can read chunks via rules-aligned visibility query
  await assertSucceeds(
    bobDb.collection("community_addons").doc("chunked_1").collection("chunks")
      .where("visibility", "==", "public")
      .get()
  );

  // Bob cannot spoof Alice's authorId or delete Alice's chunks
  await assertFails(
    bobDb.collection("community_addons").doc("chunked_1").collection("chunks").doc("2").set({
      authorId: ALICE_UID,
      visibility: "public",
      chunkIndex: 2,
      dataBase64: "AAAA",
      createdAt: now,
    })
  );
  await assertFails(
    bobDb.collection("community_addons").doc("chunked_1").collection("chunks").doc("0").delete()
  );

  // Alice can delete her own chunks
  await assertSucceeds(
    aliceDb.collection("community_addons").doc("chunked_1").collection("chunks").doc("0").delete()
  );
});

test("Addon likes and creator follows (including self-follow) enforce strict ownership and +/-1 likeCount bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("community_addons").doc("social_1").set(validUrlAddon(ALICE_UID))
  );

  // Bob likes Alice's addon (deterministic key + likeCount +1 on addon without existing likeCount)
  const bobLikeId = `${BOB_UID}__social_1`;
  await assertSucceeds(
    bobDb.collection("addon_likes").doc(bobLikeId).set({
      userId: BOB_UID,
      addonId: "social_1",
      visibility: "public",
      createdAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("community_addons").doc("social_1").update({
      likeCount: 1,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Bob cannot jump likeCount by +5
  await assertFails(
    bobDb.collection("community_addons").doc("social_1").update({
      likeCount: 6,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Bob can unlike (-1) and delete his own like doc, but Alice cannot delete Bob's like doc
  await assertFails(aliceDb.collection("addon_likes").doc(bobLikeId).delete());
  await assertSucceeds(
    bobDb.collection("community_addons").doc("social_1").update({
      likeCount: 0,
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertSucceeds(bobDb.collection("addon_likes").doc(bobLikeId).delete());

  // Bob follows Alice, and Alice can also follow herself ("seguirse por si mismos")
  const bobFollowsAlice = `${BOB_UID}__${ALICE_UID}`;
  const aliceFollowsSelf = `${ALICE_UID}__${ALICE_UID}`;
  await assertSucceeds(
    bobDb.collection("creator_follows").doc(bobFollowsAlice).set({
      followerId: BOB_UID,
      creatorId: ALICE_UID,
      creatorName: "AliceVoxel",
      visibility: "public",
      createdAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("creator_follows").doc(aliceFollowsSelf).set({
      followerId: ALICE_UID,
      creatorId: ALICE_UID,
      creatorName: "AliceVoxel",
      visibility: "public",
      createdAt: now,
    })
  );

  // Bob cannot spoof a follow on Alice's behalf or delete Alice's follow
  await assertFails(
    bobDb.collection("creator_follows").doc(`${ALICE_UID}__${BOB_UID}`).set({
      followerId: ALICE_UID,
      creatorId: BOB_UID,
      creatorName: "Bob",
      visibility: "public",
      createdAt: now,
    })
  );
  await assertFails(bobDb.collection("creator_follows").doc(aliceFollowsSelf).delete());

  // Aligned public follow list query succeeds
  await assertSucceeds(
    bobDb.collection("creator_follows").where("visibility", "==", "public").get()
  );
});

test("Public creator profiles allow owner editing (name, bio, gamertag, avatar), public read, and block PII or cross-user edits", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);
  const sampleAvatar = "/9j/4AAQSkZJRgABAQAAAQABAAD/2wBDAAgGBgcGBQgHBwcJCQgK";

  await assertSucceeds(
    aliceDb.collection("creator_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "AliceBedrock",
      bio: "Creo mods y addons de supervivencia para Minecraft Bedrock.",
      gamertag: "AliceCraftPE",
      avatarBase64: sampleAvatar,
      visibility: "public",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice can edit her displayName, bio, gamertag, and avatar
  await assertSucceeds(
    aliceDb.collection("creator_profiles").doc(ALICE_UID).update({
      displayName: "Alice Mods PE",
      bio: "Addons 1.21+ con modelos 3D",
      gamertag: "AliceModsPE",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Bob can read Alice's public profile and query public profiles
  await assertSucceeds(bobDb.collection("creator_profiles").doc(ALICE_UID).get());
  await assertSucceeds(
    bobDb.collection("creator_profiles").where("visibility", "==", "public").get()
  );

  // Bob cannot edit or delete Alice's creator profile
  await assertFails(
    bobDb.collection("creator_profiles").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertFails(bobDb.collection("creator_profiles").doc(ALICE_UID).delete());

  // Email / PII injection into public creator profile is rejected
  await assertFails(
    aliceDb.collection("creator_profiles").doc(ALICE_UID).update({
      email: "alice@example.com",
      updatedAt: new Date(Date.now() - 300),
    })
  );
});

test("First-time get() on non-existent own creator_profile, addon_like, and creator_follow succeeds without PERMISSION_DENIED", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Own non-existent creator_profile get() must succeed, followed by minimal bootstrap create
  await assertSucceeds(aliceDb.collection("creator_profiles").doc(ALICE_UID).get());
  const now = new Date(Date.now() - 1000);
  await assertSucceeds(
    aliceDb.collection("creator_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "ma2633325",
      visibility: "public",
      createdAt: now,
      updatedAt: now,
    })
  );
  // Another user's non-existent creator_profile get() must fail
  await assertFails(aliceDb.collection("creator_profiles").doc(BOB_UID).get());

  // Own non-existent addon_like get() must succeed (used by toggleAddonLike transaction)
  await assertSucceeds(bobDb.collection("addon_likes").doc(`${BOB_UID}__addon_xyz`).get());
  // Another user's non-existent addon_like get() must fail
  await assertFails(aliceDb.collection("addon_likes").doc(`${BOB_UID}__addon_xyz`).get());

  // Own non-existent creator_follow get() must succeed
  await assertSucceeds(bobDb.collection("creator_follows").doc(`${BOB_UID}__${ALICE_UID}`).get());
  // Another user's non-existent creator_follow get() must fail
  await assertFails(aliceDb.collection("creator_follows").doc(`${BOB_UID}__${ALICE_UID}`).get());
});





