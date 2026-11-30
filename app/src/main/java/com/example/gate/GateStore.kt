package com.example.gate

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.util.UUID

/** Separate local database: GATE never writes into KapiKluska/T1 collections. */
class GateStore(context: Context) : SQLiteOpenHelper(context.applicationContext, "gate_operations.db", null, 4) {
    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE gate_deliveries(id TEXT PRIMARY KEY NOT NULL, reference TEXT NOT NULL, kind TEXT NOT NULL CHECK(kind IN ('IMPORT','EXPORT')), supplier TEXT NOT NULL, planned_units INTEGER NOT NULL CHECK(planned_units>=0), gross_weight_kg REAL, alley TEXT NOT NULL, notes TEXT NOT NULL, created_at INTEGER NOT NULL, closed_at INTEGER, ramp TEXT, arrival_at INTEGER, planned_at INTEGER)""")
        db.execSQL("""CREATE TABLE gate_units(id TEXT PRIMARY KEY NOT NULL, delivery_id TEXT NOT NULL REFERENCES gate_deliveries(id), external_code TEXT NOT NULL UNIQUE, unit_type TEXT NOT NULL, length_cm REAL, width_cm REAL, height_cm REAL, state TEXT NOT NULL, dispatch_id TEXT, created_at INTEGER NOT NULL)""")
        db.execSQL("""CREATE TABLE gate_dispatches(id TEXT PRIMARY KEY NOT NULL, reference TEXT NOT NULL, vehicle TEXT NOT NULL, driver TEXT NOT NULL, created_at INTEGER NOT NULL, completed_at INTEGER)""")
        db.execSQL("""CREATE TABLE gate_dispatch_units(dispatch_id TEXT NOT NULL REFERENCES gate_dispatches(id), unit_id TEXT NOT NULL UNIQUE REFERENCES gate_units(id), loaded_at INTEGER, PRIMARY KEY(dispatch_id,unit_id))""")
        db.execSQL("CREATE TABLE gate_photos(id TEXT PRIMARY KEY NOT NULL, delivery_id TEXT NOT NULL REFERENCES gate_deliveries(id), relative_path TEXT NOT NULL, display_name TEXT NOT NULL, created_at INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE gate_audit(id TEXT PRIMARY KEY NOT NULL, delivery_id TEXT, unit_code TEXT, action TEXT NOT NULL, details TEXT NOT NULL, created_at INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE gate_dispatch_reopen_history(id TEXT PRIMARY KEY NOT NULL, dispatch_id TEXT NOT NULL REFERENCES gate_dispatches(id), reason TEXT NOT NULL, reopened_by TEXT NOT NULL, previous_completed_at INTEGER NOT NULL, reopened_at INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX idx_gate_dispatch_reopen_dispatch ON gate_dispatch_reopen_history(dispatch_id)")
        db.execSQL("CREATE INDEX idx_gate_units_code ON gate_units(external_code)")
        db.execSQL("CREATE INDEX idx_gate_photos_delivery ON gate_photos(delivery_id)")
        db.execSQL("CREATE INDEX idx_gate_audit_time ON gate_audit(created_at)")
        db.execSQL("CREATE INDEX idx_gate_audit_unit_code ON gate_audit(unit_code)")
        db.execSQL("CREATE INDEX idx_gate_units_delivery ON gate_units(delivery_id)")
        db.execSQL("CREATE INDEX idx_gate_units_state ON gate_units(state)")
        db.execSQL("CREATE INDEX idx_gate_dispatch_units_dispatch ON gate_dispatch_units(dispatch_id)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE gate_deliveries ADD COLUMN ramp TEXT")
            db.execSQL("ALTER TABLE gate_deliveries ADD COLUMN arrival_at INTEGER")
            db.execSQL("CREATE TABLE IF NOT EXISTS gate_photos(id TEXT PRIMARY KEY NOT NULL, delivery_id TEXT NOT NULL REFERENCES gate_deliveries(id), relative_path TEXT NOT NULL, display_name TEXT NOT NULL, created_at INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE IF NOT EXISTS gate_audit(id TEXT PRIMARY KEY NOT NULL, delivery_id TEXT, unit_code TEXT, action TEXT NOT NULL, details TEXT NOT NULL, created_at INTEGER NOT NULL)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_gate_units_code ON gate_units(external_code)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_gate_photos_delivery ON gate_photos(delivery_id)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_gate_audit_time ON gate_audit(created_at)")
        }
        if (oldVersion < 3) {
            db.execSQL("CREATE TABLE IF NOT EXISTS gate_dispatch_reopen_history(id TEXT PRIMARY KEY NOT NULL, dispatch_id TEXT NOT NULL REFERENCES gate_dispatches(id), reason TEXT NOT NULL, reopened_by TEXT NOT NULL, previous_completed_at INTEGER NOT NULL, reopened_at INTEGER NOT NULL)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_gate_dispatch_reopen_dispatch ON gate_dispatch_reopen_history(dispatch_id)")
        }
        if (oldVersion < 4) {
            db.execSQL("ALTER TABLE gate_deliveries ADD COLUMN planned_at INTEGER")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_gate_audit_unit_code ON gate_audit(unit_code)")
        }
    }

    @Synchronized
    fun createDelivery(
        reference: String,
        kind: GateDeliveryKind,
        supplier: String,
        plannedUnits: Int,
        grossWeightKg: Double?,
        alley: String,
        notes: String,
        plannedAt: Long? = null,
        operatorName: String = ""
    ): GateResult<GateDelivery> {
        val ref = reference.trim()
        if (ref.isBlank()) return GateResult.Error("Podaj numer awizacji / referencję.")
        if (plannedUnits < 0) return GateResult.Error("Planowana liczba jednostek nie może być ujemna.")
        if (grossWeightKg != null && grossWeightKg < 0.0) return GateResult.Error("Waga całkowita nie może być ujemna.")
        if (alley.isBlank()) return GateResult.Error("Podaj tymczasową alejkę lub strefę.")
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val bySuffix = operatorName.trim().takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
        return try {
            writableDatabase.insertOrThrow("gate_deliveries", null, ContentValues().apply {
                put("id", id)
                put("reference", ref)
                put("kind", kind.name)
                put("supplier", supplier.trim())
                put("planned_units", plannedUnits)
                if (grossWeightKg != null) put("gross_weight_kg", grossWeightKg)
                put("alley", alley.trim())
                put("notes", notes.trim())
                put("created_at", now)
                if (plannedAt != null) put("planned_at", plannedAt)
            })
            writeAudit(id, null, "DELIVERY_CREATED", "Utworzono awizację $ref / ${kind.name} (plan: $plannedUnits szt., strefa: ${alley.trim()})$bySuffix", now)
            GateResult.Success(
                GateDelivery(
                    id = id,
                    reference = ref,
                    kind = kind,
                    supplier = supplier.trim(),
                    plannedUnits = plannedUnits,
                    grossWeightKg = grossWeightKg,
                    alley = alley.trim(),
                    notes = notes.trim(),
                    createdAt = now,
                    plannedAt = plannedAt
                )
            )
        } catch (_: Exception) {
            GateResult.Error("Nie udało się zapisać dostawy. Sprawdź referencję.")
        }
    }

    @Synchronized
    fun closeDelivery(deliveryId: String, closedBy: String = ""): GateResult<GateDelivery> {
        val db = writableDatabase
        val row = db.rawQuery(
            "SELECT reference,planned_units,arrival_at,closed_at,(SELECT COUNT(*) FROM gate_units WHERE delivery_id=gate_deliveries.id) FROM gate_deliveries WHERE id=?",
            arrayOf(deliveryId)
        ).use { c ->
            if (!c.moveToFirst()) return GateResult.Error("Nie znaleziono dostawy.")
            if (!c.isNull(3)) return GateResult.Error("Dostawa jest już zamknięta.")
            if (c.isNull(2)) return GateResult.Error("Przed zamknięciem potwierdź przyjazd i przypisz rampę.")
            Triple(c.getString(0), c.getInt(1), c.getInt(4))
        }
        val now = System.currentTimeMillis()
        val changed = db.update(
            "gate_deliveries",
            ContentValues().apply { put("closed_at", now) },
            "id=? AND closed_at IS NULL",
            arrayOf(deliveryId)
        )
        if (changed != 1) return GateResult.Error("Nie udało się zamknąć dostawy.")
        val bySuffix = closedBy.trim().takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
        writeAudit(
            deliveryId,
            null,
            "DELIVERY_CLOSED",
            "Zamknięto dostawę ${row.first} (przyjęto ${row.third} / plan ${row.second} szt.)$bySuffix",
            now
        )
        val updated = listDeliveries().firstOrNull { it.id == deliveryId }
            ?: return GateResult.Error("Nie udało się odczytać zamkniętej dostawy.")
        return GateResult.Success(updated)
    }

    @Synchronized
    fun addUnit(
        deliveryId: String,
        scannedExternalCode: String,
        unitType: String,
        lengthCm: Double?,
        widthCm: Double?,
        heightCm: Double?,
        operatorName: String = ""
    ): GateResult<GateUnit> {
        val code = scannedExternalCode.trim()
        if (code.isBlank()) return GateResult.Error("Zeskanuj istniejący kod E-Bramy.")
        if (unitType.isBlank()) return GateResult.Error("Podaj typ jednostki.")
        if (listOf(lengthCm, widthCm, heightCm).any { it != null && it <= 0.0 }) {
            return GateResult.Error("Wymiary muszą być większe od zera.")
        }
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val bySuffix = operatorName.trim().takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
        return try {
            val db = writableDatabase
            db.beginTransaction()
            try {
                val arrived = db.rawQuery(
                    "SELECT closed_at,arrival_at FROM gate_deliveries WHERE id=?",
                    arrayOf(deliveryId)
                ).use { c ->
                    if (!c.moveToFirst()) return GateResult.Error("Nie znaleziono dostawy.")
                    if (!c.isNull(0)) return GateResult.Error("Dostawa jest zamknięta.")
                    !c.isNull(1)
                }
                if (!arrived) return GateResult.Error("Najpierw potwierdź przyjazd i przypisz rampę.")
                db.insertOrThrow("gate_units", null, ContentValues().apply {
                    put("id", id)
                    put("delivery_id", deliveryId)
                    put("external_code", code)
                    put("unit_type", unitType.trim())
                    if (lengthCm != null) put("length_cm", lengthCm)
                    if (widthCm != null) put("width_cm", widthCm)
                    if (heightCm != null) put("height_cm", heightCm)
                    put("state", GateUnitState.IN_STAGING.name)
                    put("created_at", now)
                })
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            writeAudit(deliveryId, code, "UNIT_REGISTERED", "Zarejestrowano jednostkę $code (${unitType.trim()})$bySuffix", now)
            GateResult.Success(
                GateUnit(id, deliveryId, code, unitType.trim(), lengthCm, widthCm, heightCm, GateUnitState.IN_STAGING, null, now)
            )
        } catch (_: android.database.sqlite.SQLiteConstraintException) {
            GateResult.Error("Kod E-Bramy jest już zarejestrowany. Duplikat odrzucony.")
        } catch (_: Exception) {
            GateResult.Error("Nie udało się zapisać jednostki.")
        }
    }

    @Synchronized
    fun removeStagingUnit(unitId: String, operatorName: String = ""): GateResult<Boolean> {
        val db = writableDatabase
        val info = db.rawQuery(
            """SELECT u.delivery_id, u.external_code, u.state, u.dispatch_id, d.closed_at
               FROM gate_units u JOIN gate_deliveries d ON d.id=u.delivery_id
               WHERE u.id=?""",
            arrayOf(unitId)
        ).use { c ->
            if (!c.moveToFirst()) return GateResult.Error("Nie znaleziono jednostki.")
            if (!c.isNull(4)) return GateResult.Error("Dostawa jest już zamknięta — nie można usunąć jednostki.")
            if (c.getString(2) != GateUnitState.IN_STAGING.name || !c.isNull(3)) {
                return GateResult.Error("Jednostka jest już przypisana do wydania.")
            }
            c.getString(0) to c.getString(1)
        }
        val deleted = db.delete("gate_units", "id=? AND state=? AND dispatch_id IS NULL", arrayOf(unitId, GateUnitState.IN_STAGING.name))
        if (deleted != 1) return GateResult.Error("Nie udało się usunąć jednostki.")
        val bySuffix = operatorName.trim().takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
        writeAudit(info.first, info.second, "UNIT_REMOVED", "Usunięto błędnie zeskanowaną jednostkę ${info.second}$bySuffix")
        return GateResult.Success(true)
    }

    fun listDeliveries(): List<GateDelivery> {
        val result = mutableListOf<GateDelivery>()
        readableDatabase.rawQuery(
            """SELECT d.id,d.reference,d.kind,d.supplier,d.planned_units,d.gross_weight_kg,d.alley,d.notes,d.created_at,d.closed_at,
               (SELECT COUNT(*) FROM gate_units u WHERE u.delivery_id=d.id),d.ramp,d.arrival_at,d.planned_at
               FROM gate_deliveries d ORDER BY d.created_at DESC""",
            null
        ).use { c ->
            while (c.moveToNext()) result += c.toGateDelivery()
        }
        return result
    }

    fun listUnits(deliveryId: String): List<GateUnit> {
        val result = mutableListOf<GateUnit>()
        readableDatabase.rawQuery(
            "SELECT id,delivery_id,external_code,unit_type,length_cm,width_cm,height_cm,state,dispatch_id,created_at FROM gate_units WHERE delivery_id=? ORDER BY created_at DESC",
            arrayOf(deliveryId)
        ).use { c ->
            while (c.moveToNext()) result += c.toGateUnit()
        }
        return result
    }

    fun listAllUnits(limit: Int = 500): List<GateUnit> {
        val result = mutableListOf<GateUnit>()
        readableDatabase.rawQuery(
            "SELECT id,delivery_id,external_code,unit_type,length_cm,width_cm,height_cm,state,dispatch_id,created_at FROM gate_units ORDER BY created_at DESC LIMIT ?",
            arrayOf(limit.coerceIn(1, 2000).toString())
        ).use { c ->
            while (c.moveToNext()) result += c.toGateUnit()
        }
        return result
    }

    fun listAvailableStagingUnits(): List<GateUnit> {
        val result = mutableListOf<GateUnit>()
        readableDatabase.rawQuery(
            "SELECT id,delivery_id,external_code,unit_type,length_cm,width_cm,height_cm,state,dispatch_id,created_at FROM gate_units WHERE state=? AND dispatch_id IS NULL ORDER BY created_at DESC",
            arrayOf(GateUnitState.IN_STAGING.name)
        ).use { c ->
            while (c.moveToNext()) result += c.toGateUnit()
        }
        return result
    }

    fun listDispatchUnits(dispatchId: String): List<GateDispatchUnitItem> {
        val result = mutableListOf<GateDispatchUnitItem>()
        readableDatabase.rawQuery(
            """SELECT u.id,u.delivery_id,u.external_code,u.unit_type,u.length_cm,u.width_cm,u.height_cm,u.state,u.dispatch_id,u.created_at,du.loaded_at
               FROM gate_dispatch_units du
               JOIN gate_units u ON u.id=du.unit_id
               WHERE du.dispatch_id=?
               ORDER BY CASE WHEN du.loaded_at IS NULL THEN 0 ELSE 1 END, u.external_code ASC""",
            arrayOf(dispatchId)
        ).use { c ->
            while (c.moveToNext()) {
                val unit = c.toGateUnit()
                val loadedAt = if (c.isNull(10)) null else c.getLong(10)
                result += GateDispatchUnitItem(unit = unit, loadedAt = loadedAt)
            }
        }
        return result
    }

    fun getUnitTrace(unitId: String): GateUnitTrace? {
        val row = readableDatabase.rawQuery(
            """SELECT u.id,u.delivery_id,u.external_code,u.unit_type,u.length_cm,u.width_cm,u.height_cm,u.state,u.dispatch_id,u.created_at,
                      d.reference,d.kind,d.supplier,d.alley,d.ramp,d.arrival_at,
                      disp.reference,disp.vehicle,du.loaded_at
               FROM gate_units u
               JOIN gate_deliveries d ON d.id=u.delivery_id
               LEFT JOIN gate_dispatches disp ON disp.id=u.dispatch_id
               LEFT JOIN gate_dispatch_units du ON du.unit_id=u.id AND du.dispatch_id=u.dispatch_id
               WHERE u.id=?""",
            arrayOf(unitId)
        ).use { c ->
            if (!c.moveToFirst()) return null
            val unit = c.toGateUnit()
            GateUnitTrace(
                unit = unit,
                deliveryReference = c.getString(10),
                deliveryKind = GateDeliveryKind.valueOf(c.getString(11)),
                supplier = c.getString(12),
                alley = c.getString(13),
                ramp = if (c.isNull(14)) null else c.getString(14),
                arrivedAt = if (c.isNull(15)) null else c.getLong(15),
                dispatchReference = if (c.isNull(16)) null else c.getString(16),
                vehicle = if (c.isNull(17)) null else c.getString(17),
                loadedAt = if (c.isNull(18)) null else c.getLong(18),
                history = emptyList()
            )
        }
        val history = readableDatabase.rawQuery(
            "SELECT id,delivery_id,unit_code,action,details,created_at FROM gate_audit WHERE unit_code=? OR delivery_id=? ORDER BY created_at DESC LIMIT 40",
            arrayOf(row.unit.externalCode, row.unit.deliveryId)
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        GateAuditEvent(
                            c.getString(0),
                            if (c.isNull(1)) null else c.getString(1),
                            if (c.isNull(2)) null else c.getString(2),
                            c.getString(3),
                            c.getString(4),
                            c.getLong(5)
                        )
                    )
                }
            }
        }
        return row.copy(history = history)
    }

    @Synchronized
    fun createDispatch(
        reference: String,
        vehicle: String,
        driver: String,
        scannedCodes: List<String>,
        operatorName: String = ""
    ): GateResult<GateDispatch> {
        val codes = scannedCodes.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (reference.isBlank() || vehicle.isBlank()) return GateResult.Error("Numer wydania i pojazd są wymagane.")
        if (codes.isEmpty()) return GateResult.Error("Zeskanuj co najmniej jeden kod E-Bramy.")
        val bySuffix = operatorName.trim().takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
        return try {
            val db = writableDatabase
            val dispatchId = UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            db.beginTransaction()
            try {
                val unitIds = mutableListOf<String>()
                codes.forEach { code ->
                    db.rawQuery("SELECT id,state,dispatch_id FROM gate_units WHERE external_code=?", arrayOf(code)).use { c ->
                        if (!c.moveToFirst()) throw IllegalStateException("Kod $code nie istnieje w rejestrze GATE.")
                        if (c.getString(1) != GateUnitState.IN_STAGING.name || !c.isNull(2)) {
                            throw IllegalStateException("Kod $code nie jest dostępny do wydania.")
                        }
                        unitIds += c.getString(0)
                    }
                }
                db.insertOrThrow("gate_dispatches", null, ContentValues().apply {
                    put("id", dispatchId)
                    put("reference", reference.trim())
                    put("vehicle", vehicle.trim())
                    put("driver", driver.trim())
                    put("created_at", now)
                })
                unitIds.forEach { unitId ->
                    db.insertOrThrow("gate_dispatch_units", null, ContentValues().apply {
                        put("dispatch_id", dispatchId)
                        put("unit_id", unitId)
                    })
                    db.update(
                        "gate_units",
                        ContentValues().apply {
                            put("state", GateUnitState.ASSIGNED_TO_LOAD.name)
                            put("dispatch_id", dispatchId)
                        },
                        "id=?",
                        arrayOf(unitId)
                    )
                }
                db.setTransactionSuccessful()
                writeAudit(null, null, "DISPATCH_CREATED", "Wydanie ${reference.trim()}: ${unitIds.size} jedn., pojazd ${vehicle.trim()}$bySuffix", now)
                GateResult.Success(GateDispatch(dispatchId, reference.trim(), vehicle.trim(), driver.trim(), now, unitCount = unitIds.size))
            } finally {
                db.endTransaction()
            }
        } catch (e: Exception) {
            GateResult.Error(e.message ?: "Nie udało się utworzyć wydania.")
        }
    }

    @Synchronized
    fun scanForDispatch(dispatchId: String, externalCode: String, operatorName: String = ""): GateResult<GateUnit> {
        val code = externalCode.trim()
        if (code.isBlank()) return GateResult.Error("Zeskanuj kod E-Bramy.")
        val bySuffix = operatorName.trim().takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
        return try {
            val db = writableDatabase
            val unit = db.rawQuery(
                "SELECT u.id,u.delivery_id,u.external_code,u.unit_type,u.length_cm,u.width_cm,u.height_cm,u.state,u.dispatch_id,u.created_at FROM gate_units u JOIN gate_dispatch_units du ON du.unit_id=u.id WHERE du.dispatch_id=? AND u.external_code=?",
                arrayOf(dispatchId, code)
            ).use { c ->
                if (!c.moveToFirst()) return GateResult.Error("Kod $code nie należy do tego wydania.")
                c.toGateUnit()
            }
            if (unit.state == GateUnitState.LOADED) return GateResult.Error("Jednostka została już zeskanowana.")
            if (unit.dispatchId != dispatchId) return GateResult.Error("Jednostka należy do innego wydania.")
            db.beginTransaction()
            try {
                db.update("gate_units", ContentValues().apply { put("state", GateUnitState.LOADED.name) }, "id=?", arrayOf(unit.id))
                db.update("gate_dispatch_units", ContentValues().apply { put("loaded_at", System.currentTimeMillis()) }, "dispatch_id=? AND unit_id=?", arrayOf(dispatchId, unit.id))
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            writeAudit(unit.deliveryId, code, "UNIT_LOADED", "Potwierdzono skan załadunku $code dla wydania $dispatchId$bySuffix")
            GateResult.Success(unit.copy(state = GateUnitState.LOADED))
        } catch (_: Exception) {
            GateResult.Error("Błąd podczas weryfikacji skanu załadunkowego.")
        }
    }

    @Synchronized
    fun completeDispatch(dispatchId: String, operatorName: String = ""): GateResult<Boolean> {
        val db = writableDatabase
        val counts = db.rawQuery(
            "SELECT COUNT(*),SUM(CASE WHEN loaded_at IS NOT NULL THEN 1 ELSE 0 END) FROM gate_dispatch_units WHERE dispatch_id=?",
            arrayOf(dispatchId)
        ).use { c ->
            if (c.moveToFirst()) c.getInt(0) to c.getInt(1) else 0 to 0
        }
        if (counts.first == 0) return GateResult.Error("Wydanie nie zawiera jednostek.")
        if (counts.first != counts.second) return GateResult.Error("Załadunek niekompletny: ${counts.second}/${counts.first}.")
        val changed = db.update("gate_dispatches", ContentValues().apply { put("completed_at", System.currentTimeMillis()) }, "id=? AND completed_at IS NULL", arrayOf(dispatchId))
        val bySuffix = operatorName.trim().takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
        return if (changed == 1) {
            writeAudit(null, null, "DISPATCH_COMPLETED", "Zamknięto wydanie $dispatchId$bySuffix")
            GateResult.Success(true)
        } else {
            GateResult.Error("Wydanie jest już zamknięte lub nie istnieje.")
        }
    }

    fun listDispatches(): List<GateDispatch> {
        val result = mutableListOf<GateDispatch>()
        readableDatabase.rawQuery(
            """SELECT d.id,d.reference,d.vehicle,d.driver,d.created_at,d.completed_at,COUNT(du.unit_id),COALESCE(SUM(CASE WHEN du.loaded_at IS NOT NULL THEN 1 ELSE 0 END),0)
               FROM gate_dispatches d LEFT JOIN gate_dispatch_units du ON du.dispatch_id=d.id
               GROUP BY d.id ORDER BY d.created_at DESC""",
            null
        ).use { c ->
            while (c.moveToNext()) result += GateDispatch(
                c.getString(0), c.getString(1), c.getString(2), c.getString(3), c.getLong(4),
                if (c.isNull(5)) null else c.getLong(5), c.getInt(6), c.getInt(7)
            )
        }
        return result
    }

    @Synchronized
    fun reopenDispatch(dispatchId: String, reason: String, reopenedBy: String): GateResult<GateDispatch> {
        val cleanReason = reason.trim()
        if (cleanReason.length < 8) return GateResult.Error("Podaj konkretny powód (minimum 8 znaków).")
        if (reopenedBy.isBlank()) return GateResult.Error("Brak identyfikacji kierownika.")
        val db = writableDatabase
        return try {
            db.beginTransaction()
            val previousCompletedAt = db.rawQuery(
                "SELECT completed_at FROM gate_dispatches WHERE id=?", arrayOf(dispatchId)
            ).use { c ->
                if (!c.moveToFirst()) throw IllegalStateException("Nie znaleziono wydania.")
                if (c.isNull(0)) throw IllegalStateException("Wydanie nie jest zamknięte.")
                c.getLong(0)
            }
            val now = System.currentTimeMillis()
            db.insertOrThrow("gate_dispatch_reopen_history", null, ContentValues().apply {
                put("id", UUID.randomUUID().toString())
                put("dispatch_id", dispatchId)
                put("reason", cleanReason)
                put("reopened_by", reopenedBy.trim())
                put("previous_completed_at", previousCompletedAt)
                put("reopened_at", now)
            })
            db.update("gate_dispatches", ContentValues().apply { putNull("completed_at") }, "id=? AND completed_at IS NOT NULL", arrayOf(dispatchId))
            db.update("gate_dispatch_units", ContentValues().apply { putNull("loaded_at") }, "dispatch_id=?", arrayOf(dispatchId))
            db.execSQL(
                "UPDATE gate_units SET state=? WHERE dispatch_id=?",
                arrayOf(GateUnitState.ASSIGNED_TO_LOAD.name, dispatchId)
            )
            writeAudit(null, null, "DISPATCH_REOPENED", "Kierownik $reopenedBy ponownie otworzył wydanie $dispatchId. Powód: $cleanReason", now)
            db.setTransactionSuccessful()
            GateResult.Success(listDispatches().first { it.id == dispatchId })
        } catch (e: Exception) {
            GateResult.Error(e.message ?: "Nie udało się ponownie otworzyć wydania.")
        } finally {
            if (db.inTransaction()) db.endTransaction()
        }
    }

    fun listRecentDispatchReopenHistory(limit: Int = 50): List<GateDispatchReopenEvent> {
        val result = mutableListOf<GateDispatchReopenEvent>()
        readableDatabase.rawQuery(
            "SELECT id,dispatch_id,reason,reopened_by,previous_completed_at,reopened_at FROM gate_dispatch_reopen_history ORDER BY reopened_at DESC LIMIT ?",
            arrayOf(limit.coerceIn(1, 200).toString())
        ).use { c ->
            while (c.moveToNext()) result += GateDispatchReopenEvent(
                c.getString(0), c.getString(1), c.getString(2), c.getString(3), c.getLong(4), c.getLong(5)
            )
        }
        return result
    }

    fun listDispatchReopenHistory(dispatchId: String): List<GateDispatchReopenEvent> {
        val result = mutableListOf<GateDispatchReopenEvent>()
        readableDatabase.rawQuery(
            "SELECT id,dispatch_id,reason,reopened_by,previous_completed_at,reopened_at FROM gate_dispatch_reopen_history WHERE dispatch_id=? ORDER BY reopened_at DESC",
            arrayOf(dispatchId)
        ).use { c ->
            while (c.moveToNext()) result += GateDispatchReopenEvent(
                c.getString(0), c.getString(1), c.getString(2), c.getString(3), c.getLong(4), c.getLong(5)
            )
        }
        return result
    }

    @Synchronized
    fun confirmArrival(deliveryId: String, ramp: String, operatorName: String = ""): GateResult<GateDelivery> {
        val cleanRamp = ramp.trim()
        if (cleanRamp.isBlank()) return GateResult.Error("Wpisz numer rampy.")
        val now = System.currentTimeMillis()
        val db = writableDatabase
        val changed = db.update("gate_deliveries", ContentValues().apply {
            put("ramp", cleanRamp)
            put("arrival_at", now)
        }, "id=? AND closed_at IS NULL", arrayOf(deliveryId))
        if (changed != 1) return GateResult.Error("Dostawa nie istnieje albo jest zamknięta.")
        val bySuffix = operatorName.trim().takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
        writeAudit(deliveryId, null, "ARRIVAL_CONFIRMED", "Potwierdzono przyjazd. Rampa: $cleanRamp$bySuffix", now)
        val d = listDeliveries().firstOrNull { it.id == deliveryId }
            ?: return GateResult.Error("Nie udało się odczytać dostawy.")
        return GateResult.Success(d)
    }

    @Synchronized
    fun addDeliveryPhoto(deliveryId: String, relativePath: String, displayName: String, operatorName: String = ""): GateResult<GatePhoto> {
        if (relativePath.isBlank()) return GateResult.Error("Brak ścieżki zdjęcia.")
        val exists = readableDatabase.rawQuery("SELECT closed_at FROM gate_deliveries WHERE id=?", arrayOf(deliveryId)).use { c ->
            if (!c.moveToFirst()) return GateResult.Error("Nie znaleziono dostawy.")
            if (!c.isNull(0)) return GateResult.Error("Dostawa jest zamknięta — nie można dodać zdjęcia.")
            true
        }
        if (!exists) return GateResult.Error("Nie znaleziono dostawy.")
        val photo = GatePhoto(UUID.randomUUID().toString(), deliveryId, relativePath, displayName.ifBlank { "Zdjęcie dostawy" }, System.currentTimeMillis())
        val bySuffix = operatorName.trim().takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
        return try {
            writableDatabase.insertOrThrow("gate_photos", null, ContentValues().apply {
                put("id", photo.id)
                put("delivery_id", deliveryId)
                put("relative_path", relativePath)
                put("display_name", photo.displayName)
                put("created_at", photo.createdAt)
            })
            writeAudit(deliveryId, null, "PHOTO_ADDED", "Dodano dokumentację: ${photo.displayName}$bySuffix", photo.createdAt)
            GateResult.Success(photo)
        } catch (_: Exception) {
            GateResult.Error("Nie udało się zapisać dokumentacji zdjęciowej.")
        }
    }

    @Synchronized
    fun deleteDeliveryPhoto(photoId: String, operatorName: String = ""): GateResult<GatePhoto> {
        val db = writableDatabase
        val photo = db.rawQuery(
            """SELECT p.id,p.delivery_id,p.relative_path,p.display_name,p.created_at,d.closed_at
               FROM gate_photos p JOIN gate_deliveries d ON d.id=p.delivery_id
               WHERE p.id=?""",
            arrayOf(photoId)
        ).use { c ->
            if (!c.moveToFirst()) return GateResult.Error("Nie znaleziono zdjęcia.")
            if (!c.isNull(5)) return GateResult.Error("Dostawa jest zamknięta — nie można usunąć zdjęcia.")
            GatePhoto(c.getString(0), c.getString(1), c.getString(2), c.getString(3), c.getLong(4))
        }
        val deleted = db.delete("gate_photos", "id=?", arrayOf(photoId))
        if (deleted != 1) return GateResult.Error("Nie udało się usunąć zdjęcia.")
        val bySuffix = operatorName.trim().takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
        writeAudit(photo.deliveryId, null, "PHOTO_DELETED", "Usunięto dokumentację: ${photo.displayName}$bySuffix")
        return GateResult.Success(photo)
    }

    fun listDeliveryPhotos(deliveryId: String): List<GatePhoto> {
        val result = mutableListOf<GatePhoto>()
        readableDatabase.rawQuery(
            "SELECT id,delivery_id,relative_path,display_name,created_at FROM gate_photos WHERE delivery_id=? ORDER BY created_at DESC",
            arrayOf(deliveryId)
        ).use { c ->
            while (c.moveToNext()) result += GatePhoto(c.getString(0), c.getString(1), c.getString(2), c.getString(3), c.getLong(4))
        }
        return result
    }

    fun searchUnits(query: String, stateFilter: GateUnitState? = null): List<GateUnit> {
        val term = query.trim()
        val hasQuery = term.isNotBlank()
        if (!hasQuery && stateFilter == null) return listAllUnits(200)

        val whereClauses = mutableListOf<String>()
        val args = mutableListOf<String>()
        if (hasQuery) {
            whereClauses += "(u.external_code LIKE ? OR u.unit_type LIKE ? OR u.delivery_id IN (SELECT id FROM gate_deliveries WHERE reference LIKE ? OR supplier LIKE ? OR alley LIKE ?))"
            repeat(5) { args += "%$term%" }
        }
        if (stateFilter != null) {
            whereClauses += "u.state=?"
            args += stateFilter.name
        }
        val sql = """SELECT u.id,u.delivery_id,u.external_code,u.unit_type,u.length_cm,u.width_cm,u.height_cm,u.state,u.dispatch_id,u.created_at
                     FROM gate_units u WHERE ${whereClauses.joinToString(" AND ")} ORDER BY u.created_at DESC LIMIT 200"""
        val result = mutableListOf<GateUnit>()
        readableDatabase.rawQuery(sql, args.toTypedArray()).use { c ->
            while (c.moveToNext()) result += c.toGateUnit()
        }
        return result
    }

    fun getStats(): GateStats {
        val db = readableDatabase
        val openDeliveries = db.rawQuery("SELECT COUNT(*) FROM gate_deliveries WHERE closed_at IS NULL", null).use { if (it.moveToFirst()) it.getInt(0) else 0 }
        val closedDeliveries = db.rawQuery("SELECT COUNT(*) FROM gate_deliveries WHERE closed_at IS NOT NULL", null).use { if (it.moveToFirst()) it.getInt(0) else 0 }
        val stagingUnits = db.rawQuery("SELECT COUNT(*) FROM gate_units WHERE state=?", arrayOf(GateUnitState.IN_STAGING.name)).use { if (it.moveToFirst()) it.getInt(0) else 0 }
        val openDispatches = db.rawQuery("SELECT COUNT(*) FROM gate_dispatches WHERE completed_at IS NULL", null).use { if (it.moveToFirst()) it.getInt(0) else 0 }
        val totalPhotos = db.rawQuery("SELECT COUNT(*) FROM gate_photos", null).use { if (it.moveToFirst()) it.getInt(0) else 0 }
        return GateStats(openDeliveries, closedDeliveries, stagingUnits, openDispatches, totalPhotos)
    }

    fun listAudit(limit: Int = 150): List<GateAuditEvent> {
        val result = mutableListOf<GateAuditEvent>()
        readableDatabase.rawQuery(
            "SELECT id,delivery_id,unit_code,action,details,created_at FROM gate_audit ORDER BY created_at DESC LIMIT ?",
            arrayOf(limit.coerceIn(1, 500).toString())
        ).use { c ->
            while (c.moveToNext()) result += GateAuditEvent(
                c.getString(0),
                if (c.isNull(1)) null else c.getString(1),
                if (c.isNull(2)) null else c.getString(2),
                c.getString(3),
                c.getString(4),
                c.getLong(5)
            )
        }
        return result
    }

    @Synchronized
    private fun writeAudit(deliveryId: String?, unitCode: String?, action: String, details: String, at: Long = System.currentTimeMillis()) {
        writableDatabase.insertOrThrow("gate_audit", null, ContentValues().apply {
            put("id", UUID.randomUUID().toString())
            if (deliveryId != null) put("delivery_id", deliveryId)
            if (unitCode != null) put("unit_code", unitCode)
            put("action", action)
            put("details", details)
            put("created_at", at)
        })
    }

    private fun android.database.Cursor.toGateDelivery(): GateDelivery = GateDelivery(
        id = getString(0),
        reference = getString(1),
        kind = GateDeliveryKind.valueOf(getString(2)),
        supplier = getString(3),
        plannedUnits = getInt(4),
        grossWeightKg = if (isNull(5)) null else getDouble(5),
        alley = getString(6),
        notes = getString(7),
        createdAt = getLong(8),
        closedAt = if (isNull(9)) null else getLong(9),
        actualUnits = getInt(10),
        ramp = if (isNull(11)) null else getString(11),
        arrivedAt = if (isNull(12)) null else getLong(12),
        plannedAt = if (isNull(13)) null else getLong(13)
    )

    private fun android.database.Cursor.toGateUnit(): GateUnit = GateUnit(
        id = getString(0),
        deliveryId = getString(1),
        externalCode = getString(2),
        unitType = getString(3),
        lengthCm = if (isNull(4)) null else getDouble(4),
        widthCm = if (isNull(5)) null else getDouble(5),
        heightCm = if (isNull(6)) null else getDouble(6),
        state = GateUnitState.valueOf(getString(7)),
        dispatchId = if (isNull(8)) null else getString(8),
        createdAt = getLong(9)
    )
}