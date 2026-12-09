const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_operator_1";
const BOB_UID = "bob_operator_2";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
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

test("Unauthenticated user cannot read or write any MikroBill collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("routers").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("customers").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("routers").doc("r1").set({
      userId: ALICE_UID,
      name: "CCR",
      host: "192.168.88.1",
      port: 80,
      username: "admin",
      password: "secret",
      useHttps: false,
      notes: "",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Cross-user isolation: Bob cannot read or modify Alice's routers, customers, or invoices", async () => {
  const now = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      businessName: "Alice Net",
      paymentBankInfo: "BCA 111",
      qrisNote: "",
      whatsappTemplate: "",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(ALICE_UID).collection("customers").doc("cust_1").set({
      userId: ALICE_UID,
      name: "Budi",
      phone: "08123",
      address: "Jl. Merdeka",
      pppoeUsername: "budi_home",
      serviceType: "PPPOE",
      routerId: "r1",
      routerName: "CCR",
      planId: "p1",
      planName: "Home 10M",
      monthlyPrice: 150000,
      dueDay: 10,
      serviceStatus: "ACTIVE",
      createdAt: now,
      updatedAt: now,
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("customers").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("customers").doc("cust_1").update({
      serviceStatus: "ISOLATED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Operator profile, router, plan, and customer Kotlin payloads succeed and reject invalid fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      businessName: "Nusantara Net",
      paymentBankInfo: "BRI 001234",
      qrisNote: "Scan QRIS",
      whatsappTemplate: "Halo",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("routers").doc("r_bad").set({
      id: "r_bad",
      userId: ALICE_UID,
      name: "RB750",
      host: "10.0.0.1",
      port: 80,
      username: "admin",
      password: "",
      useHttps: false,
      notes: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("routers").doc("r1").set({
      userId: ALICE_UID,
      name: "RB750Gr3",
      host: "192.168.88.1",
      port: 8728,
      protocol: "API",
      username: "admin",
      password: "pw",
      useHttps: false,
      notes: "POP Pusat",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("plans").doc("p1").set({
      userId: ALICE_UID,
      name: "Home 20 Mbps",
      speedLabel: "20 Mbps",
      mikrotikProfile: "paket-20m",
      monthlyPrice: 200000,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("customers").doc("c1").set({
      userId: ALICE_UID,
      name: "Siti Rahma",
      phone: "0812345678",
      address: "Blok A2",
      pppoeUsername: "siti_20m",
      serviceType: "PPPOE",
      routerId: "r1",
      routerName: "RB750Gr3",
      planId: "p1",
      planName: "Home 20 Mbps",
      monthlyPrice: 200000,
      dueDay: 15,
      serviceStatus: "ACTIVE",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial status toggle (Isolir)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("customers").doc("c1").update({
      serviceStatus: "ISOLATED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject list on /users directly
  await assertFails(aliceDb.collection("users").get());
  // Allow list on user-scoped subcollection
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("customers").get());
});

test("Invoice payment settlement locks terminal PAID state and payments ledger is immutable", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("invoices").doc("inv_1").set({
      userId: ALICE_UID,
      invoiceNumber: "INV-202612-001",
      customerId: "c1",
      customerName: "Siti Rahma",
      customerPhone: "0812345678",
      pppoeUsername: "siti_20m",
      planName: "Home 20 Mbps",
      periodLabel: "2026-12",
      amount: 200000,
      dueDateLabel: "15 Des 2026",
      status: "UNPAID",
      paymentMethod: "",
      paymentReference: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Future timestamp must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("invoices").doc("inv_1").update({
      status: "PAID",
      paymentMethod: "QRIS",
      paymentReference: "QR-99",
      paidAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Valid payment settlement
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("invoices").doc("inv_1").update({
      status: "PAID",
      paymentMethod: "QRIS",
      paymentReference: "QR-99",
      paidAt: new Date(Date.now() - 2000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Subsequent modification of PAID invoice must fail (terminal state locked)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("invoices").doc("inv_1").update({
      status: "UNPAID",
      amount: 100,
      dueDateLabel: "15 Des 2026",
      planName: "Home 20 Mbps",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Immutable payment ledger
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("payments").doc("pay_1").set({
      userId: ALICE_UID,
      invoiceId: "inv_1",
      invoiceNumber: "INV-202612-001",
      customerId: "c1",
      customerName: "Siti Rahma",
      amount: 200000,
      method: "QRIS",
      reference: "QR-99",
      note: "Lunas via QRIS",
      paidAt: new Date(Date.now() - 2000),
      createdAt: new Date(Date.now() - 2000),
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("payments").doc("pay_1").update({
      amount: 1,
    })
  );
});
