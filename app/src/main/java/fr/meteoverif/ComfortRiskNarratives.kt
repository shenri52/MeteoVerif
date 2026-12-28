package fr.meteoverif

/** Builds short, evidence-based French explanations from the same assessments shown in the UI. */
internal object ComfortRiskNarratives {
    private fun evidenceFor(models: List<ModelComfortRisk>, category: String, rank: Int, forRisk: Boolean = false): List<String> {
        val notes = models.filter { model ->
            val assessment = when (category) {
                "wind" -> model.wind
                "temperature" -> model.temperature
                "rain" -> model.rain
                else -> model.phenomena
            }
            if (forRisk) assessment.risk?.rank == rank else assessment.comfort?.rank == rank
        }.flatMap { model ->
            when (category) {
                "wind" -> model.wind.notes
                "temperature" -> model.temperature.notes
                "rain" -> model.rain.notes
                else -> model.phenomena.notes
            }
        }
        val preferred = when (category) {
            "wind" -> notes.filter { it.contains("Vent moyen compatible") || it.contains("Rafale") }
            "temperature" -> notes.filter {
                it.contains("Humidex") || it.contains("Windchill") || it.contains("Température réelle")
            }
            "rain" -> notes.filter { it.contains("Intensité moyenne") || it.contains("Pluie mesurable continue") }
            else -> notes
        }
        return preferred.distinct().take(2)
    }

    private fun windSourceDescription(models: List<ModelComfortRisk>): String {
        val compatible = models.filter { model ->
            model.wind.notes.any { it.contains("Vent moyen compatible") }
        }.map { it.provider }.distinct()
        return when {
            compatible.size == 1 && compatible.single() == "MET Norway" ->
                "le vent moyen évalué par MET Norway, seule source dont la définition est compatible avec les seuils sur 10 minutes"
            compatible.isNotEmpty() ->
                "le vent moyen évalué par ${compatible.joinToString(", ")}"
            else -> "les signaux de vent et les rafales, examinés séparément"
        }
    }

    private fun windRiskDescription(models: List<ModelComfortRisk>): String {
        val compatible = models.filter { model ->
            model.wind.notes.any { it.contains("Vent moyen compatible") }
        }.map { it.provider }.distinct()
        return if (compatible.size == 1 && compatible.single() == "MET Norway") {
            "les signaux de vent et de rafales, avec un vent moyen comparable aux seuils uniquement sur MET Norway"
        } else {
            "les signaux de vent et de rafales, en tenant compte des définitions propres à chaque source"
        }
    }

    fun comfort(hours: List<HourComfortRisk>, level: ComfortLevel?): String {
        if (level == null) {
            return "Confort non évaluable : les données disponibles ne permettent pas de comparer suffisamment les conditions ressenties."
        }
        val models = hours.flatMap { it.models }
        if (level.rank == 1) {
            val positive = "Aucun facteur évalué ne signale de gêne marquée. Les données manquantes restent signalées séparément."
            return if (hours.any { it.incomplete }) {
                "$positive Certaines données restent toutefois incomplètes ; l'évaluation est à lire avec prudence."
            } else positive
        }

        val temperatureNotes = models.filter { it.temperature.comfort?.rank == level.rank }
            .flatMap { it.temperature.notes }
        val drivers = listOf(
            "wind" to models.any { it.wind.comfort?.rank == level.rank },
            "temperature" to models.any { model ->
                model.temperature.comfort?.rank == level.rank &&
                    model.temperature.notes.none { it.contains("Aucun indice de chaleur") }
            },
            "rain" to models.any { it.rain.comfort?.rank == level.rank },
            "phenomena" to models.any { it.phenomena.comfort?.rank == level.rank }
        ).filter { it.second }.map { it.first }

        val reasons = drivers.mapNotNull {
            when (it) {
                "wind" -> windSourceDescription(models)
                "temperature" -> when {
                    temperatureNotes.any { it.contains("Humidex") } -> "la chaleur et l'humidité augmentent la gêne ressentie"
                    temperatureNotes.any { it.contains("Windchill") } -> "le froid ressenti et l'exposition au vent réduisent le confort"
                    else -> "les températures prévues sont moins adaptées à une sortie"
                }
                "rain" -> "les précipitations prévues diminuent le confort"
                "phenomena" -> "un phénomène météorologique signalé peut gêner les activités extérieures"
                else -> null
            }
        }.distinct()

        val explanation = when {
            reasons.isEmpty() -> "Les paramètres exploitables conduisent à ce niveau de confort sur la période."
            reasons.size == 1 -> "Ce classement s'explique principalement parce que ${reasons.single()}."
            else -> "Ce classement s'explique notamment parce que ${reasons.dropLast(1).joinToString(", ")}, et que ${reasons.last()}."
        }
        val evidence = drivers.flatMap { evidenceFor(models, it, level.rank) }.distinct().take(3)
        val withEvidence = if (evidence.isEmpty()) explanation
        else "$explanation Éléments disponibles : ${evidence.joinToString(" ")}"
        return if (hours.any { it.incomplete }) {
            "$withEvidence Certaines données sont incomplètes ou incompatibles ; l'évaluation reste prudente."
        } else withEvidence
    }

    fun risk(hours: List<HourComfortRisk>, level: RiskLevel?): String {
        if (hours.isEmpty() || hours.any { it.officialVigilance == null } || level == null) {
            return "Risque non évaluable : la vigilance officielle Météo-France n'a pas pu être vérifiée pour toute la période."
        }
        val levels = hours.mapNotNull { it.officialVigilance }.distinct()
        val labels = levels.map { vigilance ->
            when (vigilance) {
                DepartmentVigilance.GREEN -> "verte"
                DepartmentVigilance.YELLOW -> "jaune"
                DepartmentVigilance.ORANGE -> "orange"
                DepartmentVigilance.RED -> "rouge"
            }
        }
        return if (labels.size == 1) {
            "Le niveau de risque reprend la vigilance officielle Météo-France : \${labels.single()}."
        } else {
            "La vigilance officielle Météo-France varie sur la période : \${labels.joinToString(" puis ")}."
        }
    }
}
