package com.example.util

import com.example.R
import com.example.model.Subject
import com.example.model.TopicModel
import com.example.model.UnitModel

/**
 * Universal Visual Asset Registry for APPSC Prep Platform
 * Maps every Subject, Unit, and Topic in the syllabus to guaranteed, high-resolution,
 * locally bundled landscape card vector assets.
 * Eliminates blank cards, handles offline mode gracefully, and guarantees instant zero-lag rendering.
 */
object CardAssetRegistry {

    fun getSubjectDrawable(subjectId: String, subjectName: String = ""): Int {
        val sId = subjectId.lowercase().trim()
        val sName = subjectName.lowercase().trim()

        return when {
            sId.contains("geo") || sName.contains("geography") || sName.contains("environment") -> {
                R.drawable.img_subj_geography
            }
            sId.contains("pol") || sId.contains("constitution") || sName.contains("polity") || sName.contains("constitution") -> {
                R.drawable.img_subj_polity_india
            }
            sId.contains("soc") || sName.contains("society") || sName.contains("social") -> {
                R.drawable.img_subj_polity_society
            }
            sId.contains("mental") || sId.contains("ma") || sName.contains("mental ability") || sName.contains("reasoning") -> {
                R.drawable.img_subj_mental_ability
            }
            sId.contains("eco") || sName.contains("economy") -> {
                R.drawable.img_subj_economy_reasoning
            }
            sId.contains("ca") || sId.contains("current") || sName.contains("current affairs") -> {
                R.drawable.img_subj_current_affairs
            }
            sId.contains("sci") || sName.contains("science") || sName.contains("technology") -> {
                R.drawable.img_subj_science_affairs
            }
            sId.contains("hist") || sId.contains("aph") || sName.contains("history") || sName.contains("andhra") -> {
                R.drawable.img_subj_history
            }
            else -> R.drawable.img_subj_history
        }
    }

    fun getUnitDrawable(unitId: String, unitName: String = "", subjectId: String = ""): Int {
        val uId = unitId.lowercase().trim()
        val uName = unitName.lowercase().trim()

        return when {
            uId.contains("geo") || uName.contains("geography") || uName.contains("physical") || uName.contains("environment") -> {
                R.drawable.img_subj_geography
            }
            uId.contains("pol") || uName.contains("constitution") || uName.contains("fundamental rights") ||
                uName.contains("panchayati") || uName.contains("union & state") || uName.contains("polity") -> {
                R.drawable.img_subj_polity_india
            }
            uId.contains("soc") || uName.contains("society") || uName.contains("welfare") -> {
                R.drawable.img_subj_polity_society
            }
            uId.contains("ma") || uId.contains("mental") ||
                uName.contains("logical") || uName.contains("analytical") || uName.contains("numeracy") ||
                uName.contains("data interpretation") || uName.contains("mental ability") || uName.contains("reasoning") -> {
                R.drawable.img_subj_mental_ability
            }
            uId.contains("eco") || uName.contains("economy") || uName.contains("planning") || uName.contains("bifurcation") -> {
                R.drawable.img_subj_economy_reasoning
            }
            uId.contains("ca") || uId.contains("current") ||
                uName.contains("current affairs") || uName.contains("international") || uName.contains("summits") ||
                uName.contains("national") -> {
                R.drawable.img_subj_current_affairs
            }
            uId.contains("sci") || uName.contains("technology") || uName.contains("space") || uName.contains("energy") -> {
                R.drawable.img_subj_science_affairs
            }
            uId.contains("hist") || uId.contains("aph") ||
                uName.contains("ancient") || uName.contains("medieval") || uName.contains("modern") ||
                uName.contains("freedom") || uName.contains("1857") || uName.contains("dynasties") ||
                uName.contains("movement") || uName.contains("state formation") || uName.contains("andhra") -> {
                R.drawable.img_subj_history
            }
            else -> getSubjectDrawable(subjectId, unitName)
        }
    }

    fun getTopicDrawable(topicId: String, topicName: String = "", unitId: String = "", subjectId: String = ""): Int {
        val tId = topicId.lowercase().trim()
        val tName = topicName.lowercase().trim()

        return when {
            tId.contains("geo") || tName.contains("physiographic") || tName.contains("drainage") ||
                tName.contains("minerals") || tName.contains("ports") || tName.contains("geography") -> {
                R.drawable.img_subj_geography
            }
            tId.contains("pol") || tName.contains("preamble") || tName.contains("fundamental rights") ||
                tName.contains("dpsp") || tName.contains("parliament") || tName.contains("executive") ||
                tName.contains("amendment") || tName.contains("constitution") -> {
                R.drawable.img_subj_polity_india
            }
            tId.contains("soc") || tName.contains("family") || tName.contains("marriage") || tName.contains("caste") ||
                tName.contains("poverty") || tName.contains("women") || tName.contains("child") || tName.contains("society") -> {
                R.drawable.img_subj_polity_society
            }
            tId.contains("ma") || tId.contains("mental") ||
                tName.contains("deductive") || tName.contains("coding") || tName.contains("percentages") ||
                tName.contains("ratios") || tName.contains("charts") || tName.contains("reasoning") -> {
                R.drawable.img_subj_mental_ability
            }
            tId.contains("eco") || tName.contains("national income") ||
                tName.contains("niti") || tName.contains("banking") || tName.contains("gross product") ||
                tName.contains("reorganisation") || tName.contains("economy") -> {
                R.drawable.img_subj_economy_reasoning
            }
            tId.contains("ca") || tId.contains("current") ||
                tName.contains("summits") || tName.contains("treaties") || tName.contains("governance") ||
                tName.contains("flagship") || tName.contains("polavaram") || tName.contains("schemes") ||
                tName.contains("current affairs") -> {
                R.drawable.img_subj_current_affairs
            }
            tId.contains("sci") || tName.contains("isro") || tName.contains("satellite") || tName.contains("missile") ||
                tName.contains("renewable") || tName.contains("climate") || tName.contains("energy") -> {
                R.drawable.img_subj_science_affairs
            }
            tId.contains("hist") || tId.contains("aph") ||
                tName.contains("indus") || tName.contains("vedic") || tName.contains("mauryan") ||
                tName.contains("gupta") || tName.contains("1857") || tName.contains("nationalism") ||
                tName.contains("gandhian") || tName.contains("independence") || tName.contains("satavahana") ||
                tName.contains("ikshvaku") || tName.contains("kakatiya") || tName.contains("vijayanagara") ||
                tName.contains("kandukuri") || tName.contains("potti sreeramulu") -> {
                R.drawable.img_subj_history
            }
            else -> getUnitDrawable(unitId, topicName, subjectId)
        }
    }
}
