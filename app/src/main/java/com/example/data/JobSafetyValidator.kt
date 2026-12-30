package com.example.data

object JobSafetyValidator {

    private val suspiciousPhrases = listOf(
        "registration fee",
        "register fee",
        "joining fee",
        "advance fee",
        "advance money",
        "advance payment",
        "security deposit",
        "refundable deposit",
        "training fee",
        "processing fee",
        "form fee",
        "id card fee",
        "uniform fee",
        "kit charge",
        "document charge",
        "pay first",
        "send money",
        "upi first",
        "paise pehle",
        "paisa pehle",
        "paisa bhejo",
        "fee lagti",
        "fee dena",
        "charge lagega",
        "deposit mandatory",
        "double money",
        "guaranteed income",
        "daily crypto",
        "telegram task",
        "like and earn",
        "refer and earn",
        "investment required",
    )

    fun normalizeText(raw: String): String =
        raw.trim().lowercase().replace(Regex("\\s+"), " ")

    fun makeDedupKey(title: String, company: String, location: String): String =
        "${normalizeText(title)}|${normalizeText(company)}|${normalizeText(location)}"

    fun isDuplicateJob(
        title: String,
        company: String,
        location: String,
        existingJobs: List<JobPosting>,
    ): Boolean {
        val candidate = makeDedupKey(title, company, location)
        if (candidate == "||") return false
        return existingJobs.any { job ->
            job.status != JobStatus.REJECTED.value &&
                makeDedupKey(job.title, job.company, job.location) == candidate
        }
    }

    fun findSuspiciousKeywords(
        title: String,
        company: String,
        description: String,
    ): List<String> {
        val combined = normalizeText("$title $company $description")
        return suspiciousPhrases.filter { phrase -> combined.contains(phrase) }
    }
}
