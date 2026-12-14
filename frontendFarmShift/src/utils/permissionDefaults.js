// Compatibility defaults for offline demo and isolated view tests. Server policy is authoritative.
export const PERMISSION_DEFAULTS = {
  "dashboard.view": [
    "ROLE_FARM_OWNER",
    "ROLE_ACCOUNTANT"
  ],
  "farm.access": [
    "ROLE_FARM_OWNER",
    "ROLE_FARM_WORKER"
  ],
  "farm.view": [
    "ROLE_FARM_OWNER",
    "ROLE_ACCOUNTANT",
    "ROLE_FARM_WORKER"
  ],
  "farm.manage": [
    "ROLE_FARM_OWNER"
  ],
  "cycle.manage": [
    "ROLE_FARM_OWNER"
  ],
  "cycle.harvest": [
    "ROLE_FARM_OWNER",
    "ROLE_ACCOUNTANT"
  ],
  "journal.access": [
    "ROLE_FARM_OWNER",
    "ROLE_FARM_WORKER"
  ],
  "journal.view": [
    "ROLE_FARM_OWNER",
    "ROLE_ACCOUNTANT",
    "ROLE_FARM_WORKER"
  ],
  "journal.write": [
    "ROLE_FARM_OWNER",
    "ROLE_FARM_WORKER"
  ],
  "journal.check": [
    "ROLE_FARM_OWNER",
    "ROLE_FARM_WORKER"
  ],
  "journal.undo": [
    "ROLE_FARM_OWNER"
  ],
  "disease.write": [
    "ROLE_FARM_OWNER",
    "ROLE_FARM_WORKER"
  ],
  "disease.delete": [
    "ROLE_FARM_OWNER"
  ],
  "expense.view": [
    "ROLE_FARM_OWNER",
    "ROLE_ACCOUNTANT"
  ],
  "expense.manage": [
    "ROLE_FARM_OWNER",
    "ROLE_ACCOUNTANT"
  ],
  "inventory.view": [
    "ROLE_FARM_OWNER",
    "ROLE_ACCOUNTANT",
    "ROLE_FARM_WORKER"
  ],
  "inventory.finance": [
    "ROLE_FARM_OWNER",
    "ROLE_ACCOUNTANT"
  ],
  "inventory.manage": [
    "ROLE_FARM_OWNER"
  ],
  "stock.view": [
    "ROLE_FARM_OWNER",
    "ROLE_ACCOUNTANT",
    "ROLE_FARM_WORKER"
  ],
  "stock.create": [
    "ROLE_FARM_OWNER",
    "ROLE_ACCOUNTANT",
    "ROLE_FARM_WORKER"
  ],
  "stock.categories": [
    "ROLE_FARM_OWNER",
    "ROLE_ACCOUNTANT"
  ],
  "stock.cancel": [
    "ROLE_FARM_OWNER",
    "ROLE_ACCOUNTANT"
  ],
  "purchase.view": [
    "ROLE_FARM_OWNER",
    "ROLE_ACCOUNTANT"
  ],
  "purchase.create": [
    "ROLE_FARM_OWNER",
    "ROLE_ACCOUNTANT"
  ],
  "purchase.edit": [
    "ROLE_FARM_OWNER",
    "ROLE_ACCOUNTANT"
  ],
  "purchase.cancel": [
    "ROLE_FARM_OWNER",
    "ROLE_ACCOUNTANT"
  ],
  "purchase.import": [
    "ROLE_FARM_OWNER",
    "ROLE_ACCOUNTANT"
  ],
  "purchase.pay": [
    "ROLE_FARM_OWNER",
    "ROLE_ACCOUNTANT"
  ],
  "sales.view": [
    "ROLE_FARM_OWNER",
    "ROLE_ACCOUNTANT"
  ],
  "sales.create": [
    "ROLE_FARM_OWNER",
    "ROLE_ACCOUNTANT"
  ],
  "sales.edit": [
    "ROLE_FARM_OWNER",
    "ROLE_ACCOUNTANT"
  ],
  "sales.pay": [
    "ROLE_FARM_OWNER",
    "ROLE_ACCOUNTANT"
  ],
  "supplier.edit": [
    "ROLE_FARM_OWNER",
    "ROLE_ACCOUNTANT"
  ],
  "supplier.delete": [
    "ROLE_FARM_OWNER"
  ],
  "tags.manage": [
    "ROLE_FARM_OWNER"
  ],
  "debt.view": [
    "ROLE_FARM_OWNER",
    "ROLE_ACCOUNTANT"
  ],
  "iot.access": [
    "ROLE_FARM_OWNER"
  ],
  "iot.view": [
    "ROLE_FARM_OWNER",
    "ROLE_FARM_WORKER"
  ],
  "iot.publish": [
    "ROLE_FARM_OWNER",
    "ROLE_FARM_WORKER"
  ],
  "iot.manage": [
    "ROLE_FARM_OWNER"
  ],
  "camera.view": [
    "ROLE_FARM_OWNER",
    "ROLE_ACCOUNTANT",
    "ROLE_FARM_WORKER"
  ],
  "camera.manage": [
    "ROLE_FARM_OWNER"
  ],
  "reports.view": [
    "ROLE_FARM_OWNER",
    "ROLE_ACCOUNTANT"
  ],
  "reports.export": [
    "ROLE_FARM_OWNER",
    "ROLE_ACCOUNTANT"
  ],
  "ai.use": [
    "ROLE_FARM_OWNER",
    "ROLE_ACCOUNTANT",
    "ROLE_FARM_WORKER"
  ],
  "ai.finance": [
    "ROLE_FARM_OWNER",
    "ROLE_ACCOUNTANT"
  ],
  "ai.stock": [
    "ROLE_FARM_OWNER",
    "ROLE_ACCOUNTANT"
  ],
  "ai.harvest": [
    "ROLE_FARM_OWNER"
  ],
  "ai.voice": [
    "ROLE_FARM_OWNER",
    "ROLE_ACCOUNTANT",
    "ROLE_FARM_WORKER"
  ],
  "purchase.ocr": [
    "ROLE_FARM_OWNER",
    "ROLE_ACCOUNTANT"
  ],
  "sales.ocr": [
    "ROLE_FARM_OWNER",
    "ROLE_ACCOUNTANT"
  ]
};
