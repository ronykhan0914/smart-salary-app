package com.ronykhan.smart.salary.taqwa

import android.content.Context

/**
 * গ্রামের নামের পূর্ণ তালিকা — মূল অ্যাপের bangladesh-geo.json-এর
 * selectedUnion.villages হুবহু (৬৯,৭২৩টি নাম, ৪,৫৪০ ইউনিয়ন)।
 * Asset ফাইলে প্রতি লাইনে একটি ইউনিয়নের গ্রামগুলো tab-বিভক্ত, লাইনের ক্রম
 * BdGeo-র ইউনিয়ন ক্রমের (মূল geo ফাইলের ক্রম) সঙ্গে হুবহু এক।
 * মূল অ্যাপের datalist-এর মতোই নির্বাচিত ইউনিয়নের গ্রাম সাজেশন হয়;
 * হাতে লেখাও আগের মতোই যায়।
 */
object BdVillages {
    const val ASSET = "bangladesh-villages.txt"
    const val UNION_COUNT = 4540
    const val VILLAGE_COUNT = 69723

    @Volatile private var lines: List<String>? = null

    /** Asset লাইনগুলো একবার পড়ে cache; ব্যর্থ হলে খালি তালিকা (অ্যাপ থামে না)। */
    fun loadLines(context: Context): List<String> {
        lines?.let { return it }
        val loaded = try {
            context.assets.open(ASSET).bufferedReader(Charsets.UTF_8)
                .use { it.readLines() }
        } catch (e: Exception) {
            emptyList()
        }
        lines = loaded
        return loaded
    }

    /** একটি ইউনিয়নের লাইন থেকে গ্রামের নাম (মূল ক্রমে)। বিশুদ্ধ — test হয়। */
    fun parseLine(line: String): List<String> =
        if (line.isBlank()) emptyList()
        else line.split('\t').map { it.trim() }.filter { it.isNotEmpty() }

    /** unionIndex অনুযায়ী গ্রাম; index ভুল/তালিকা না থাকলে খালি। */
    fun villagesAt(allLines: List<String>, unionIndex: Int): List<String> =
        if (unionIndex in allLines.indices) parseLine(allLines[unionIndex])
        else emptyList()

    fun villagesFor(context: Context, unionIndex: Int): List<String> =
        villagesAt(loadLines(context), unionIndex)

    /**
     * সাজেশন: পূর্ণ তালিকার ক্রমে (মূল datalist), তারপর ব্যবহারকারীর
     * সংরক্ষিত গ্রাম যা তালিকায় নেই। ছাঁকনি মূল আচরণের মতোই
     * (অংশ মিল, হুবহু মিল বাদ, সর্বোচ্চ ৮টি)।
     */
    fun suggestions(fullList: List<String>, saved: List<String>,
                    query: String): List<String> =
        TaqwaStore.filterVillageSuggestions(fullList + saved, query)
}
