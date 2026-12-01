// © 2026 Khondaker Arifur Rahman. All Rights Reserved.
// BGL-IT Help — see COPYRIGHT.md. Unauthorized copying, modification or redistribution is prohibited.

package com.company.ithelpdesk.ui.shared

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

private val BANGLA_SECTIONS: List<Pair<String, String>> = listOf(
    "১. সাইন আপ" to "নিজের ইমেইল দিয়ে সাইন আপ করুন। নাম, বিভাগ ও প্রয়োজনীয় তথ্য ঠিকভাবে দিন। IT অ্যাডমিন অনুমোদন দিলে অ্যাপ ব্যবহার করতে পারবেন। পাসওয়ার্ড কারও সঙ্গে শেয়ার করবেন না।",
    "২. নতুন টিকিট" to "সমস্যার ধরন বেছে নিন, তারপর পরিষ্কার করে লিখুন অথবা Voice e bolun বাটনে বাংলায় বলুন: বিভাগ, লোকেশন/ফ্লোর/লাইন, Asset Tag থাকলে সেটি, সমস্যা কখন থেকে হচ্ছে এবং error message থাকলে সেটি। সম্ভব হলে ছবি যোগ করুন।",
    "৩. টিকিটের অবস্থা" to "টিকিট নম্বর মনে রাখুন। অ্যাপেই টিকিটের অবস্থা দেখতে পারবেন। IT বিভাগ তথ্য চাইলে একই টিকিটে উত্তর দিন; একই সমস্যার জন্য বারবার নতুন টিকিট করবেন না।",
    "৪. সমাধান হলে" to "কাজ শেষ হলে নিজে চেক করুন। ঠিক হলে confirm করুন। ঠিক না হলে ৭ দিনের মধ্যে reopen করে কী সমস্যা রয়ে গেছে লিখুন।",
    "৫. জরুরি সমস্যা" to "প্রোডাকশন বন্ধ, সার্ভার বা নেটওয়ার্ক সম্পূর্ণ বন্ধ হলে urgent টিকিট করার পাশাপাশি IT বিভাগকে সরাসরি জানান।",
    "মনে রাখুন" to "সঠিক তথ্য ও ছবি দিলে সমাধান দ্রুত হবে। অ্যাপ update চাইলে update করে নিন।",
)

private val ENGLISH_SECTIONS: List<Pair<String, String>> = listOf(
    "1. Sign up" to "Sign up with your email. Enter your name, department and required details correctly. You can use the app after an IT admin approves your account. Do not share your password with anyone.",
    "2. Raise a ticket" to "Choose the problem category, then describe it clearly or tap Voice e bolun and speak in Bangla: department, location/floor/line, asset tag if available, when the problem started, and any error message. Add a photo if possible.",
    "3. Track your ticket" to "Remember your ticket number. You can follow the status in the app. If IT asks for more information, reply in the same ticket; do not create repeated tickets for the same problem.",
    "4. When it is fixed" to "Check the fix yourself. Confirm it if the problem is solved. If not, reopen within 7 days and explain what is still wrong.",
    "5. Urgent problems" to "If production stops, or the server or network is fully down, raise an urgent ticket and also inform IT directly.",
    "Remember" to "Correct details and photos help IT solve the problem faster. Install app updates when offered.",
)

/** Short Bangla/English guide shown from the profile screen. */
@Composable
fun HowToUseDialog(onDismiss: () -> Unit) {
    var bangla by remember { mutableStateOf(true) }
    val sections = if (bangla) BANGLA_SECTIONS else ENGLISH_SECTIONS

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (bangla) "BGL-IT Help ব্যবহারের নির্দেশনা" else "How to use BGL-IT Help") },
        text = {
            Column(
                modifier = Modifier.height(440.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (bangla) {
                        Button(onClick = {}) { Text("বাংলা") }
                        OutlinedButton(onClick = { bangla = false }) { Text("English") }
                    } else {
                        OutlinedButton(onClick = { bangla = true }) { Text("বাংলা") }
                        Button(onClick = {}) { Text("English") }
                    }
                }
                sections.forEach { (title, body) ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(title, style = MaterialTheme.typography.titleSmall)
                        Text(
                            body,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text(if (bangla) "বুঝেছি" else "Got it")
            }
        },
    )
}
