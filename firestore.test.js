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
  await assertSucceeds(realAdminDb.collection("subscription_plans").doc("BASIC").set(planPayload));
});
