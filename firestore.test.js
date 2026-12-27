const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const OWNER_UID = "owner_123";
const CUSTOMER_UID = "customer_456";
const ADMIN_EMAIL = "javierapeoboste@gmail.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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

function pastDate(msOffset = 2000) {
  return new Date(Date.now() - msOffset);
}

test("Unauthenticated user is denied on all collections", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("restaurants").where("active", "==", true).get());
  await assertFails(unauth.collection("orders").where("customerId", "==", CUSTOMER_UID).get());
  await assertFails(unauth.collection("subscription_plans").where("active", "==", true).get());
});

test("User profile & saved delivery_addresses enforce strict owner isolation", async () => {
  const customerDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const ts = pastDate(5000);

  await assertSucceeds(
    customerDb.collection("users").doc(CUSTOMER_UID).set({
      userId: CUSTOMER_UID,
      displayName: "Camila Cliente",
      email: "camila@example.cl",
      role: "CUSTOMER",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cannot escalate to SUPER_ADMIN
  await assertFails(
    customerDb.collection("users").doc(CUSTOMER_UID).update({
      role: "SUPER_ADMIN",
      updatedAt: pastDate(1000),
    })
  );

  // Saved delivery address
  await assertSucceeds(
    customerDb.collection("users").doc(CUSTOMER_UID).collection("delivery_addresses").doc("addr_1").set({
      userId: CUSTOMER_UID,
      label: "Casa",
      formattedAddress: "Av. Providencia 1234, Providencia",
      commune: "Providencia",
      lat: -33.4288,
      lng: -70.6189,
      validated: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    customerDb.collection("users").doc(CUSTOMER_UID).collection("delivery_addresses").get()
  );
  await assertFails(
    ownerDb.collection("users").doc(CUSTOMER_UID).collection("delivery_addresses").get()
  );
});

test("Multi-tenant Restaurant, Location, Polygon Zone, Zone Price, and Delivery Settings parity & isolation", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const otherDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const ts = pastDate(10000);

  // Owner creates restaurant
  await assertSucceeds(
    ownerDb.collection("restaurants").doc("rest_1").set({
      ownerId: OWNER_UID,
      name: "Sabores del Pacífico",
      category: "Mariscos & Fusión",
      description: "Cocina chilena contemporánea",
      phone: "+56 9 8765 4321",
      address: "Av. Italia 1450",
      commune: "Providencia",
      subscriptionPlanId: "PRO",
      subscriptionStatus: "ACTIVE",
      commissionRatePct: 5.0,
      active: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Shadow update / commission tampering must fail for owner
  await assertFails(
    ownerDb.collection("restaurants").doc("rest_1").update({
      commissionRatePct: 0.0,
      updatedAt: pastDate(1000),
    })
  );

  // Restaurant location
  await assertSucceeds(
    ownerDb.collection("restaurants").doc("rest_1").collection("restaurant_locations").doc("primary").set({
      restaurantId: "rest_1",
      ownerId: OWNER_UID,
      address: "Av. Italia 1450",
      commune: "Providencia",
      city: "Santiago",
      lat: -33.4439,
      lng: -70.6251,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Polygon delivery zone
  await assertSucceeds(
    ownerDb.collection("restaurants").doc("rest_1").collection("delivery_zones").doc("zone_centro").set({
      restaurantId: "rest_1",
      ownerId: OWNER_UID,
      name: "Zona 1: Centro",
      colorHex: "#6D28D9",
      communes: "Providencia, Santiago Centro",
      zoneType: "POLYGON",
      vertices: [
        { lat: -33.43, lng: -70.64 },
        { lat: -33.43, lng: -70.61 },
        { lat: -33.46, lng: -70.61 },
        { lat: -33.46, lng: -70.64 },
      ],
      centerLat: -33.445,
      centerLng: -70.625,
      radiusMeters: 0.0,
      estimatedMinutes: 25,
      priority: 1,
      active: true,
      temporarilyDisabled: false,
      scheduleStart: "10:00",
      scheduleEnd: "23:30",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Non-owner cannot create or update delivery zone in rest_1
  await assertFails(
    otherDb.collection("restaurants").doc("rest_1").collection("delivery_zones").doc("zone_hack").set({
      restaurantId: "rest_1",
      ownerId: CUSTOMER_UID,
      name: "Zona Pirata",
      colorHex: "#000000",
      communes: "Las Condes",
      zoneType: "RADIUS",
      vertices: [],
      centerLat: -33.41,
      centerLng: -70.58,
      radiusMeters: 1500.0,
      estimatedMinutes: 30,
      priority: 1,
      active: true,
      temporarilyDisabled: false,
      scheduleStart: "10:00",
      scheduleEnd: "22:00",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Zone price & settings
  await assertSucceeds(
    ownerDb.collection("restaurants").doc("rest_1").collection("delivery_zone_prices").doc("price_zone_centro").set({
      zoneId: "zone_centro",
      restaurantId: "rest_1",
      ownerId: OWNER_UID,
      deliveryPriceClp: 1500,
      minOrderClp: 6000,
      currency: "CLP",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    ownerDb.collection("restaurants").doc("rest_1").collection("delivery_settings").doc("default").set({
      restaurantId: "rest_1",
      ownerId: OWNER_UID,
      freeDeliveryThresholdClp: 25000,
      conflictResolutionMode: "HIGHEST_PRIORITY",
      coverageHoursText: "10:00 - 23:30",
      deliveryPaused: false,
      providerType: "OPENSTREETMAP",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Query alignment tests (storefront + owner)
  await assertSucceeds(otherDb.collection("restaurants").where("active", "==", true).get());
  await assertSucceeds(
    otherDb.collection("restaurants").doc("rest_1").collection("delivery_zones").where("restaurantId", "==", "rest_1").get()
  );
  await assertSucceeds(
    otherDb.collection("restaurants").doc("rest_1").collection("delivery_zone_prices").where("restaurantId", "==", "rest_1").get()
  );
  await assertSucceeds(
    otherDb.collection("restaurants").doc("rest_1").collection("delivery_settings").where("restaurantId", "==", "rest_1").get()
  );
  // Unfiltered top-level restaurant list must fail for regular user
  await assertFails(otherDb.collection("restaurants").get());
});

test("Orders enforce valid restaurant + zone existence, total calculation, and status lifecycle", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const customerDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const ts = pastDate(10000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminFs = ctx.firestore();
    await adminFs.collection("restaurants").doc("rest_1").set({
      ownerId: OWNER_UID,
      name: "Bistro Santiago",
      category: "Chilena",
      description: "Platos caseros",
      phone: "+56911112222",
      address: "Merced 320",
      commune: "Santiago",
      subscriptionPlanId: "BASIC",
      subscriptionStatus: "ACTIVE",
      commissionRatePct: 8.0,
      active: true,
      createdAt: ts,
      updatedAt: ts,
    });
    await adminFs.collection("restaurants").doc("rest_1").collection("delivery_zones").doc("zone_1").set({
      restaurantId: "rest_1",
      ownerId: OWNER_UID,
      name: "Zona Centro",
      colorHex: "#6D28D9",
      communes: "Santiago",
      zoneType: "RADIUS",
      vertices: [],
      centerLat: -33.437,
      centerLng: -70.642,
      radiusMeters: 2500.0,
      estimatedMinutes: 25,
      priority: 1,
      active: true,
      temporarilyDisabled: false,
      scheduleStart: "10:00",
      scheduleEnd: "23:00",
      createdAt: ts,
      updatedAt: ts,
    });
  });

  // Valid order succeeds
  await assertSucceeds(
    customerDb.collection("orders").doc("order_1").set({
      customerId: CUSTOMER_UID,
      customerName: "Camila",
      restaurantId: "rest_1",
      restaurantName: "Bistro Santiago",
      restaurantOwnerId: OWNER_UID,
      items: [{ itemId: "m1", name: "Pastel de Choclo", quantity: 1, unitPriceClp: 9500 }],
      subtotalClp: 9500,
      deliveryFeeClp: 1500,
      totalClp: 11000,
      commissionClp: 760,
      zoneId: "zone_1",
      zoneName: "Zona Centro",
      deliveryAddress: "Alameda 900, Santiago",
      deliveryCommune: "Santiago",
      deliveryLat: -33.441,
      deliveryLng: -70.650,
      estimatedMinutes: 25,
      status: "PENDING",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Tampered total != subtotal + deliveryFee fails
  await assertFails(
    customerDb.collection("orders").doc("order_bad_total").set({
      customerId: CUSTOMER_UID,
      customerName: "Camila",
      restaurantId: "rest_1",
      restaurantName: "Bistro Santiago",
      restaurantOwnerId: OWNER_UID,
      items: [{ itemId: "m1", name: "Pastel", quantity: 1, unitPriceClp: 9500 }],
      subtotalClp: 9500,
      deliveryFeeClp: 1500,
      totalClp: 5000,
      commissionClp: 760,
      zoneId: "zone_1",
      zoneName: "Zona Centro",
      deliveryAddress: "Alameda 900",
      deliveryCommune: "Santiago",
      deliveryLat: -33.441,
      deliveryLng: -70.650,
      estimatedMinutes: 25,
      status: "PENDING",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Non-existent zone fails
  await assertFails(
    customerDb.collection("orders").doc("order_no_zone").set({
      customerId: CUSTOMER_UID,
      customerName: "Camila",
      restaurantId: "rest_1",
      restaurantName: "Bistro Santiago",
      restaurantOwnerId: OWNER_UID,
      items: [{ itemId: "m1", name: "Pastel", quantity: 1, unitPriceClp: 9500 }],
      subtotalClp: 9500,
      deliveryFeeClp: 1500,
      totalClp: 11000,
      commissionClp: 760,
      zoneId: "fake_zone",
      zoneName: "Fake",
      deliveryAddress: "Alameda 900",
      deliveryCommune: "Santiago",
      deliveryLat: -33.441,
      deliveryLng: -70.650,
      estimatedMinutes: 25,
      status: "PENDING",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Owner updates order to DELIVERED, then terminal state lock prevents further non-admin updates
  await assertSucceeds(
    ownerDb.collection("orders").doc("order_1").update({
      status: "DELIVERED",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    ownerDb.collection("orders").doc("order_1").update({
      status: "PENDING",
      updatedAt: pastDate(500),
    })
  );
});

test("SuperAdmin email_verified check blocks spoofed unverified email and allows verified SuperAdmin", async () => {
  const spoofedAdminDb = testEnv
    .authenticatedContext("spoof_uid", { email: ADMIN_EMAIL, email_verified: false })
    .firestore();
  const realAdminDb = testEnv
    .authenticatedContext("real_admin_uid", { email: ADMIN_EMAIL, email_verified: true })
    .firestore();

  const planPayload = {
    name: "BÁSICO",
    priceClp: 9990,
    commissionPct: 8.0,
    maxZones: 3,
    maxMenuItems: 40,
    featuresSummary: "Tienda digital + 3 zonas de delivery",
    active: true,
    updatedAt: pastDate(1000),
  };

  await assertFails(spoofedAdminDb.collection("subscription_plans").doc("BASIC").set(planPayload));
  // Matches MesaGoRepository.saveSubscriptionPlan: get() on non-existent doc before set()
  await assertSucceeds(realAdminDb.collection("subscription_plans").doc("BASIC").get());
  await assertSucceeds(realAdminDb.collection("subscription_plans").doc("BASIC").set(planPayload));
  // Matches SuperAdmin unfiltered observation queries in MesaGoRepository
  await assertSucceeds(realAdminDb.collection("restaurants").get());
  await assertSucceeds(realAdminDb.collection("orders").get());
});

test("Atomic createRestaurant WriteBatch creates restaurant, primary location, and default delivery_settings together", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const ts = pastDate(5000);
  const restRef = ownerDb.collection("restaurants").doc("rest_batch_1");
  const locRef = restRef.collection("restaurant_locations").doc("primary");
  const settingsRef = restRef.collection("delivery_settings").doc("default");

  const batch = ownerDb.batch();
  batch.set(restRef, {
    ownerId: OWNER_UID,
    name: "Empanadas El Roble",
    category: "Chilena",
    description: "Horno de barro",
    phone: "+56 9 5555 4444",
    address: "Av. Irarrázaval 2200",
    commune: "Ñuñoa",
    subscriptionPlanId: "BASIC",
    subscriptionStatus: "ACTIVE",
    commissionRatePct: 8.0,
    active: true,
    createdAt: ts,
    updatedAt: ts,
  });
  batch.set(locRef, {
    restaurantId: "rest_batch_1",
    ownerId: OWNER_UID,
    address: "Av. Irarrázaval 2200",
    commune: "Ñuñoa",
    city: "Santiago",
    lat: -33.453,
    lng: -70.601,
    createdAt: ts,
    updatedAt: ts,
  });
  batch.set(settingsRef, {
    restaurantId: "rest_batch_1",
    ownerId: OWNER_UID,
    freeDeliveryThresholdClp: 25000,
    conflictResolutionMode: "HIGHEST_PRIORITY",
    coverageHoursText: "09:00 - 23:30",
    deliveryPaused: false,
    providerType: "OPENSTREETMAP",
    createdAt: ts,
    updatedAt: ts,
  });

  await assertSucceeds(batch.commit());
  await assertSucceeds(restRef.collection("delivery_zone_prices").doc("price_missing").get());
});

test("Restaurant logoBase64, MenuItem imageBase64, and Order boleta fields enforce size and enum rules", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const customerDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const ts = pastDate(5000);

  await assertSucceeds(
    ownerDb.collection("restaurants").doc("rest_media").set({
      ownerId: OWNER_UID,
      name: "Café Cordillera",
      category: "Cafetería",
      description: "Café de especialidad",
      phone: "+56 9 1234 5678",
      address: "Providencia 1100",
      commune: "Providencia",
      subscriptionPlanId: "BASIC",
      subscriptionStatus: "ACTIVE",
      commissionRatePct: 8.0,
      active: true,
      logoBase64: "data:image/jpeg;base64,/9j/4AAQSkZJRgABAQAAAQABAAD/",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Update logo by owner succeeds; oversized > 160k fails
  await assertSucceeds(
    ownerDb.collection("restaurants").doc("rest_media").update({
      logoBase64: "data:image/jpeg;base64,ABC123",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    ownerDb.collection("restaurants").doc("rest_media").update({
      logoBase64: "x".repeat(160005),
      updatedAt: pastDate(500),
    })
  );

  // Menu item with photo succeeds
  await assertSucceeds(
    ownerDb.collection("restaurants").doc("rest_media").collection("menu_items").doc("item_1").set({
      restaurantId: "rest_media",
      ownerId: OWNER_UID,
      name: "Cappuccino Doble",
      description: "Grano tostado chileno",
      category: "Cafés",
      priceClp: 3500,
      available: true,
      imageBase64: "data:image/jpeg;base64,PHOTO123",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Seed zone for order creation
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("restaurants").doc("rest_media").collection("delivery_zones").doc("z1").set({
      restaurantId: "rest_media",
      ownerId: OWNER_UID,
      name: "Centro",
      colorHex: "#6D28D9",
      communes: "Providencia",
      zoneType: "RADIUS",
      vertices: [],
      centerLat: -33.43,
      centerLng: -70.61,
      radiusMeters: 2000.0,
      estimatedMinutes: 20,
      priority: 1,
      active: true,
      temporarilyDisabled: false,
      scheduleStart: "09:00",
      scheduleEnd: "22:00",
      createdAt: ts,
      updatedAt: ts,
    });
  });

  await assertSucceeds(
    customerDb.collection("orders").doc("order_boleta").set({
      customerId: CUSTOMER_UID,
      customerName: "Camila",
      restaurantId: "rest_media",
      restaurantName: "Café Cordillera",
      restaurantOwnerId: OWNER_UID,
      items: [{ itemId: "item_1", name: "Cappuccino Doble", quantity: 2, unitPriceClp: 3500 }],
      subtotalClp: 7000,
      deliveryFeeClp: 1500,
      totalClp: 8500,
      commissionClp: 560,
      zoneId: "z1",
      zoneName: "Centro",
      deliveryAddress: "Av. Nueva Providencia 1881",
      deliveryCommune: "Providencia",
      deliveryLat: -33.425,
      deliveryLng: -70.612,
      estimatedMinutes: 20,
      status: "PENDING",
      receiptFolio: "BOL-ORD001",
      netAmountClp: 7143,
      ivaClp: 1357,
      paymentMethod: "WEBPAY_PLUS",
      customerRut: "12.345.678-9",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Invalid paymentMethod fails
  await assertFails(
    customerDb.collection("orders").doc("order_bad_pay").set({
      customerId: CUSTOMER_UID,
      customerName: "Camila",
      restaurantId: "rest_media",
      restaurantName: "Café Cordillera",
      restaurantOwnerId: OWNER_UID,
      items: [{ itemId: "item_1", name: "Cappuccino Doble", quantity: 1, unitPriceClp: 3500 }],
      subtotalClp: 3500,
      deliveryFeeClp: 1500,
      totalClp: 5000,
      commissionClp: 280,
      zoneId: "z1",
      zoneName: "Centro",
      deliveryAddress: "Av. Nueva Providencia 1881",
      deliveryCommune: "Providencia",
      deliveryLat: -33.425,
      deliveryLng: -70.612,
      estimatedMinutes: 20,
      status: "PENDING",
      receiptFolio: "BOL-BADPAY",
      netAmountClp: 4202,
      ivaClp: 798,
      paymentMethod: "CRYPTO_FAKE",
      customerRut: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

