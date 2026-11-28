// © 2026 Khondaker Arifur Rahman. All Rights Reserved.
// BGL-IT Help — see COPYRIGHT.md. Unauthorized copying, modification or redistribution is prohibited.

package com.company.ithelpdesk.ui.shared

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

private val HOW_TO_USE_SECTIONS: List<Pair<String, String>> = listOf(
    "১. সাইন আপ" to "নিজের ইমেইল দিয়ে সাইন আপ করুন। নাম, বিভাগ ও প্রয়োজনীয় তথ্য ঠিকভাবে দিন। IT অ্যাডমিন অনুমোদন দিলে অ্যাপ ব্যবহার করতে পারবেন। পাসওয়ার্ড কারও সঙ্গে শেয়ার করবেন না।",
    "২. নতুন টিকিট" to "সমস্যার ধরন বেছে নিন, তারপর পরিষ্কার করে লিখুন: বিভাগ, লোকেশন/ফ্লোর/লাইন, Asset Tag থাকলে সেটি, সমস্যা কখন থেকে হচ্ছে এবং error message থাকলে সেটি। সম্ভব হলে ছবি যোগ করুন।",
    "৩. টিকিটের অবস্থা" to "টিকিট নম্বর মনে রাখুন। অ্যাপেই টিকিটের অবস্থা দেখতে পারবেন। IT বিভাগ তথ্য চাইলে একই টিকিটে উত্তর দিন; একই সমস্যার জন্য বারবার নতুন টিকিট করবেন না।",
    "৪. সমাধান হলে" to "কাজ শেষ হলে নিজে চেক করুন। ঠিক হলে confirm করুন। ঠিক না হলে ৭ দিনের মধ্যে reopen করে কী সমস্যা রয়ে গেছে লিখুন।",
    "৫. জরুরি সমস্যা" to "প্রোডাকশন বন্ধ, সার্ভার বা নেটওয়ার্ক সম্পূর্ণ বন্ধ হলে urgent টিকিট করার পাশাপাশি IT বিভাগকে সরাসরি জানান।",
    "মনে রাখুন" to "সঠিক তথ্য ও ছবি দিলে সমাধান দ্রুত হবে। অ্যাপ update চাইলে update করে নিন।",
)

/** Short Bangla guide shown from the profile screen. */
@Composable
fun HowToUseDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("BGL-IT Help ব্যবহারের নির্দেশনা") },
        text = {
            Column(
                modifier = Modifier.height(420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                HOW_TO_USE_SECTIONS.forEach { (title, body) ->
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
                Text("বুঝেছি")
            }
        },
    )
}
