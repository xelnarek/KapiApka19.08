package com.example.gate

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.util.UUID

/** Separate local database: GATE never writes into KapiKluska/T1 collections. */
class GateStore(context: Context) : SQLiteOpenHelper(context.applicationContext, "gate_operations.db", null, 1) {
    override fun onConfigure(db: SQLiteDatabase) { super.onConfigure(db); db.setForeignKeyConstraintsEnabled(true) }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE gate_deliveries(id TEXT PRIMARY KEY NOT NULL, reference TEXT NOT NULL, kind TEXT NOT NULL CHECK(kind IN ('IMPORT','EXPORT')), supplier TEXT NOT NULL, planned_units INTEGER NOT NULL CHECK(planned_units>=0), gross_weight_kg REAL, alley TEXT NOT NULL, notes TEXT NOT NULL, created_at INTEGER NOT NULL, closed_at INTEGER)""")
        db.execSQL("""CREATE TABLE gate_units(id TEXT PRIMARY KEY NOT NULL, delivery_id TEXT NOT NULL REFERENCES gate_deliveries(id), external_code TEXT NOT NULL UNIQUE, unit_type TEXT NOT NULL, length_cm REAL, width_cm REAL, height_cm REAL, state TEXT NOT NULL, dispatch_id TEXT, created_at INTEGER NOT NULL)""")
        db.execSQL("""CREATE TABLE gate_dispatches(id TEXT PRIMARY KEY NOT NULL, reference TEXT NOT NULL, vehicle TEXT NOT NULL, driver TEXT NOT NULL, created_at INTEGER NOT NULL, completed_at INTEGER)""")
        db.execSQL("""CREATE TABLE gate_dispatch_units(dispatch_id TEXT NOT NULL REFERENCES gate_dispatches(id), unit_id TEXT NOT NULL UNIQUE REFERENCES gate_units(id), loaded_at INTEGER, PRIMARY KEY(dispatch_id,unit_id))""")
        db.execSQL("CREATE INDEX idx_gate_units_delivery ON gate_units(delivery_id)")
        db.execSQL("CREATE INDEX idx_gate_units_state ON gate_units(state)")
        db.execSQL("CREATE INDEX idx_gate_dispatch_units_dispatch ON gate_dispatch_units(dispatch_id)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Add forward-only migrations here. Never drop operational records.
    }

    @Synchronized
    fun createDelivery(reference: String, kind: GateDeliveryKind, supplier: String, plannedUnits: Int,
                       grossWeightKg: Double?, alley: String, notes: String): GateResult<GateDelivery> {
        val ref = reference.trim()
        if (ref.isBlank()) return GateResult.Error("Podaj numer awizacji / referencję.")
        if (plannedUnits < 0) return GateResult.Error("Planowana liczba jednostek nie może być ujemna.")
        if (grossWeightKg != null && grossWeightKg < 0.0) return GateResult.Error("Waga całkowita nie może być ujemna.")
        if (alley.isBlank()) return GateResult.Error("Podaj tymczasową alejkę lub strefę.")
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        return try {
            writableDatabase.insertOrThrow("gate_deliveries", null, ContentValues().apply {
                put("id", id); put("reference", ref); put("kind", kind.name); put("supplier", supplier.trim())
                put("planned_units", plannedUnits); if (grossWeightKg != null) put("gross_weight_kg", grossWeightKg)
                put("alley", alley.trim()); put("notes", notes.trim()); put("created_at", now)
            })
            GateResult.Success(GateDelivery(id, ref, kind, supplier.trim(), plannedUnits, grossWeightKg, alley.trim(), notes.trim(), now))
        } catch (_: Exception) {
            GateResult.Error("Nie udało się zapisać dostawy. Sprawdź referencję.")
        }
    }

    @Synchronized
    fun addUnit(deliveryId: String, scannedExternalCode: String, unitType: String,
                lengthCm: Double?, widthCm: Double?, heightCm: Double?): GateResult<GateUnit> {
        val code = scannedExternalCode.trim()
        if (code.isBlank()) return GateResult.Error("Zeskanuj istniejący kod E-Bramy.")
        if (unitType.isBlank()) return GateResult.Error("Podaj typ jednostki.")
        if (listOf(lengthCm, widthCm, heightCm).any { it != null && it <= 0.0 })
            return GateResult.Error("Wymiary muszą być większe od zera.")
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        return try {
            val db = writableDatabase
            db.beginTransaction()
            try {
                val open = db.rawQuery("SELECT closed_at FROM gate_deliveries WHERE id=?", arrayOf(deliveryId)).use { c ->
                    if (!c.moveToFirst()) return GateResult.Error("Nie znaleziono dostawy.")
                    c.isNull(0)
                }
                if (!open) return GateResult.Error("Dostawa jest zamknięta.")
                db.insertOrThrow("gate_units", null, ContentValues().apply {
                    put("id", id); put("delivery_id", deliveryId); put("external_code", code); put("unit_type", unitType.trim())
                    if (lengthCm != null) put("length_cm", lengthCm)
                    if (widthCm != null) put("width_cm", widthCm)
                    if (heightCm != null) put("height_cm", heightCm)
                    put("state", GateUnitState.IN_STAGING.name); put("created_at", now)
                })
                db.setTransactionSuccessful()
            } finally { db.endTransaction() }
            GateResult.Success(GateUnit(id, deliveryId, code, unitType.trim(), lengthCm, widthCm, heightCm, GateUnitState.IN_STAGING, null, now))
        } catch (_: android.database.sqlite.SQLiteConstraintException) {
            GateResult.Error("Kod E-Bramy jest już zarejestrowany. Duplikat odrzucony.")
        } catch (_: Exception) { GateResult.Error("Nie udało się zapisać jednostki.") }
    }

    fun listDeliveries(): List<GateDelivery> {
        val result = mutableListOf<GateDelivery>()
        readableDatabase.rawQuery("""SELECT d.id,d.reference,d.kind,d.supplier,d.planned_units,d.gross_weight_kg,d.alley,d.notes,d.created_at,d.closed_at,(SELECT COUNT(*) FROM gate_units u WHERE u.delivery_id=d.id) FROM gate_deliveries d ORDER BY d.created_at DESC""", null).use { c ->
            while (c.moveToNext()) result += GateDelivery(c.getString(0), c.getString(1), GateDeliveryKind.valueOf(c.getString(2)),
                c.getString(3), c.getInt(4), if(c.isNull(5)) null else c.getDouble(5), c.getString(6), c.getString(7),
                c.getLong(8), if(c.isNull(9)) null else c.getLong(9), c.getInt(10))
        }
        return result
    }

    fun listUnits(deliveryId: String): List<GateUnit> {
        val result = mutableListOf<GateUnit>()
        readableDatabase.rawQuery("SELECT id,delivery_id,external_code,unit_type,length_cm,width_cm,height_cm,state,dispatch_id,created_at FROM gate_units WHERE delivery_id=? ORDER BY created_at DESC", arrayOf(deliveryId)).use { c ->
            while (c.moveToNext()) result += GateUnit(c.getString(0), c.getString(1), c.getString(2), c.getString(3),
                if(c.isNull(4)) null else c.getDouble(4), if(c.isNull(5)) null else c.getDouble(5),
                if(c.isNull(6)) null else c.getDouble(6), GateUnitState.valueOf(c.getString(7)),
                if(c.isNull(8)) null else c.getString(8), c.getLong(9))
        }
        return result
    }

    @Synchronized
    fun createDispatch(reference: String, vehicle: String, driver: String, scannedCodes: List<String>): GateResult<GateDispatch> {
        val codes = scannedCodes.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (reference.isBlank() || vehicle.isBlank()) return GateResult.Error("Numer wydania i pojazd są wymagane.")
        if (codes.isEmpty()) return GateResult.Error("Zeskanuj co najmniej jeden kod E-Bramy.")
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
                        if (c.getString(1) != GateUnitState.IN_STAGING.name || !c.isNull(2))
                            throw IllegalStateException("Kod $code nie jest dostępny do wydania.")
                        unitIds += c.getString(0)
                    }
                }
                db.insertOrThrow("gate_dispatches", null, ContentValues().apply {
                    put("id", dispatchId); put("reference", reference.trim()); put("vehicle", vehicle.trim())
                    put("driver", driver.trim()); put("created_at", now)
                })
                unitIds.forEach { unitId ->
                    db.insertOrThrow("gate_dispatch_units", null, ContentValues().apply { put("dispatch_id", dispatchId); put("unit_id", unitId) })
                    db.update("gate_units", ContentValues().apply { put("state", GateUnitState.ASSIGNED_TO_LOAD.name); put("dispatch_id", dispatchId) }, "id=?", arrayOf(unitId))
                }
                db.setTransactionSuccessful()
                GateResult.Success(GateDispatch(dispatchId, reference.trim(), vehicle.trim(), driver.trim(), now, unitCount=unitIds.size))
            } finally { db.endTransaction() }
        } catch (e: Exception) { GateResult.Error(e.message ?: "Nie udało się utworzyć wydania.") }
    }

    @Synchronized
    fun scanForDispatch(dispatchId: String, externalCode: String): GateResult<GateUnit> {
        val code = externalCode.trim()
        if (code.isBlank()) return GateResult.Error("Zeskanuj kod E-Bramy.")
        return try {
            val db = writableDatabase
            val unit = db.rawQuery("SELECT u.id,u.delivery_id,u.external_code,u.unit_type,u.length_cm,u.width_cm,u.height_cm,u.state,u.dispatch_id,u.created_at FROM gate_units u JOIN gate_dispatch_units du ON du.unit_id=u.id WHERE du.dispatch_id=? AND u.external_code=?", arrayOf(dispatchId, code)).use { c ->
                if (!c.moveToFirst()) return GateResult.Error("Kod $code nie należy do tego wydania.")
                GateUnit(c.getString(0),c.getString(1),c.getString(2),c.getString(3),
                    if(c.isNull(4)) null else c.getDouble(4),if(c.isNull(5)) null else c.getDouble(5),
                    if(c.isNull(6)) null else c.getDouble(6),GateUnitState.valueOf(c.getString(7)),
                    if(c.isNull(8)) null else c.getString(8),c.getLong(9))
            }
            if (unit.state == GateUnitState.LOADED) return GateResult.Error("Jednostka została już zeskanowana.")
            if (unit.dispatchId != dispatchId) return GateResult.Error("Jednostka należy do innego wydania.")
            db.beginTransaction()
            try {
                db.update("gate_units", ContentValues().apply { put("state", GateUnitState.LOADED.name) }, "id=?", arrayOf(unit.id))
                db.update("gate_dispatch_units", ContentValues().apply { put("loaded_at", System.currentTimeMillis()) }, "dispatch_id=? AND unit_id=?", arrayOf(dispatchId, unit.id))
                db.setTransactionSuccessful()
            } finally { db.endTransaction() }
            GateResult.Success(unit.copy(state=GateUnitState.LOADED))
        } catch (_: Exception) { GateResult.Error("Błąd podczas weryfikacji skanu załadunkowego.") }
    }

    @Synchronized
    fun completeDispatch(dispatchId: String): GateResult<Boolean> {
        val db = writableDatabase
        val counts = db.rawQuery("SELECT COUNT(*),SUM(CASE WHEN loaded_at IS NOT NULL THEN 1 ELSE 0 END) FROM gate_dispatch_units WHERE dispatch_id=?", arrayOf(dispatchId)).use { c ->
            if(c.moveToFirst()) c.getInt(0) to c.getInt(1) else 0 to 0
        }
        if (counts.first == 0) return GateResult.Error("Wydanie nie zawiera jednostek.")
        if (counts.first != counts.second) return GateResult.Error("Załadunek niekompletny: ${counts.second}/${counts.first}.")
        val changed = db.update("gate_dispatches", ContentValues().apply { put("completed_at", System.currentTimeMillis()) }, "id=? AND completed_at IS NULL", arrayOf(dispatchId))
        return if(changed == 1) GateResult.Success(true) else GateResult.Error("Wydanie jest już zamknięte lub nie istnieje.")
    }
}