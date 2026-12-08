/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.data.generator

import com.google.android.stardroid.catalog.TypeCode
import com.google.android.stardroid.catalog.pickKind
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText

/**
 * Entry point for the `:data:generator:exportPickPool` Gradle task: writes tonight's-pick pool
 * and the meteor showers from source-data/ as two TSV files, for the pick simulation in
 * `:core:events` (tonight-sheet-redesign.md §6.7). The pure module cannot read source-data/ with
 * this loader itself, so it gets the same rows the catalog is generated from.
 */
object PickPoolExport {
    @JvmStatic
    fun main(args: Array<String>) {
        require(args.size == 2) { "usage: PickPoolExport <source-data-dir> <output-dir>" }
        exportPickPool(Path.of(args[0]), Path.of(args[1]))
    }
}

fun exportPickPool(
    sourceDir: Path,
    outDir: Path,
) {
    val data = SourceDataLoader.load(sourceDir)
    val englishName =
        data.names
            .filter { it.locale == "" || it.locale == "en" }
            .sortedWith(compareBy({ it.locale != "en" }, { !it.isPrimary }))
            .groupBy { it.objectId }
            .mapValues { (_, names) -> names.first().name }
    val pool =
        data.objects
            .filter { it.featuredEquipment != null }
            .sortedBy { it.id }
            .map { o ->
                val kind = requireNotNull(TypeCode(o.type).pickKind()) { "'${o.id}' has no kind" }
                val interest = requireNotNull(o.featuredInterest) { "'${o.id}' has no interest" }
                val ra = requireNotNull(o.ra) { "'${o.id}' has no position" }
                val dec = requireNotNull(o.dec) { "'${o.id}' has no position" }
                // featuredDarkSky is a non-null Boolean (default false), so needs no check.
                tsvLine(
                    o.id,
                    o.id,
                    englishName[o.id] ?: o.id,
                    ra,
                    dec,
                    kind.name,
                    o.magnitude ?: "",
                    o.featuredEquipment,
                    interest,
                    o.featuredDarkSky,
                )
            }
    val objects = data.objects.associateBy { it.id }
    val showers =
        data.showers.sortedBy { it.objectId }.map { s ->
            val radiant = objects.getValue(s.objectId)
            val constellations =
                data.links
                    .filter { it.objectId == s.objectId }
                    .filter { it.linkedId.startsWith("constellation/") }
                    .sortedBy { it.seq }
                    .joinToString(",") { it.linkedId }
            tsvLine(
                s.objectId,
                s.objectId,
                englishName[s.objectId] ?: s.objectId,
                requireNotNull(radiant.ra) { "'${s.objectId}' has no radiant" },
                requireNotNull(radiant.dec) { "'${s.objectId}' has no radiant" },
                s.activeFrom,
                s.peak,
                s.activeTo,
                s.peakZhr,
                constellations,
            )
        }
    outDir.createDirectories()
    outDir.resolve("pool.tsv").writeText(pool.joinToString("") { "$it\n" })
    outDir.resolve("showers.tsv").writeText(showers.joinToString("") { "$it\n" })
    println("Wrote $outDir: ${pool.size} pool objects, ${showers.size} showers")
}

/** One TSV line for object [id]; fails if a field would break the line. */
private fun tsvLine(
    id: String,
    vararg fields: Any?,
): String =
    fields.joinToString("\t") { field ->
        val text = field.toString()
        require(text.none { it == '\t' || it == '\n' || it == '\r' }) {
            "'$id' has a tab or line break in '$text'"
        }
        text
    }
