package com.ronykhan.smart.salary.ui

/**
 * Terms/Privacy অফলাইন পাঠ — মূল privacy.html / terms.html-এর পূর্ণ লেখা
 * অ্যাপের ভিতরেই (ইন্টারনেট ছাড়া পড়া যায়)। অনলাইন সংস্করণই সর্বশেষ;
 * গাইড অধ্যায় থেকে অনলাইন লিংকও থাকে।
 */
internal val PRIVACY_OFFLINE_TEXT = """
গোপনীয়তা নীতি · Privacy Policy

Smart Salary App · কার্যকর হওয়ার তারিখ: ১৩ ডিসেম্বর ২০২৬

এই নীতিতে Smart Salary অ্যাপ ও এর সংশ্লিষ্ট অনলাইন সেবায় কোন তথ্য কীভাবে ব্যবহৃত হয় তা ব্যাখ্যা করা হয়েছে। অ্যাপটি ব্যবহার করার আগে নীতিটি পড়ুন।

১. আমরা কী তথ্য প্রক্রিয়া করি

অ্যাকাউন্ট ও প্রোফাইল: নাম, মোবাইল নম্বর/ইমেইল (যদি দেওয়া হয়), কর্মস্থল, পদবি, কর্মী আইডি এবং অ্যাকাউন্ট-সংক্রান্ত তথ্য।

বেতন ও কর্ম-হিসাব: বেতন কাঠামো, হাজিরা, ছুটি, ওভারটাইম, বোনাস, কর্তন, পে-স্লিপ এবং ব্যবহারকারীর যোগ করা নোট/রেকর্ড।

প্রোফাইল মিডিয়া: ব্যবহারকারী যোগ করলে ছবি, স্বাক্ষর বা পরিচয়পত্র-সংক্রান্ত ছবি/তথ্য।

ডিভাইস-সংরক্ষিত তথ্য: অ্যাপের সেটিংস, লগইন অবস্থা ও অফলাইন ব্যবহারের জন্য প্রয়োজনীয় তথ্য।

অবস্থান: নামাজের সময় ও স্থানীয় তারিখ/সময়-সংক্রান্ত সুবিধা ব্যবহার করলে, অনুমতি দেওয়ার পর GPS অবস্থান নেওয়া হতে পারে। GPS না দিলেও ম্যানুয়ালি এলাকা নির্বাচন করা যায়।

নোটিফিকেশন: নোটিফিকেশন চালু করলে ডিভাইস/পুশ টোকেন ও ডেলিভারি-সংক্রান্ত প্রযুক্তিগত তথ্য প্রক্রিয়া হতে পারে।

২. তথ্য কোথায় থাকে

কিছু তথ্য আপনার ফোন/ব্রাউজারের স্থানীয় স্টোরেজে থাকে, যাতে অফলাইনে অ্যাপ ব্যবহার করা যায়। অ্যাকাউন্ট-সিঙ্ক ও সার্ভার সুবিধা ব্যবহারের ক্ষেত্রে প্রাসঙ্গিক তথ্য Smart Salary-এর সার্ভার ও PostgreSQL ডাটাবেজে সংরক্ষিত হতে পারে। সার্ভার হোস্টিং ও ডাটাবেজ সেবা Render এবং Neon-এর অবকাঠামো ব্যবহার করে।

অ্যাপের স্থানীয় ব্যাকআপ সুবিধা চালু থাকলে ডেটার JSON snapshot আপনার ডিভাইসের স্টোরেজে সংরক্ষিত হতে পারে। কেন্দ্রীয় প্রশাসনিক ব্যাকআপ চালু ও Google Drive অনুমোদিত থাকলে সার্ভার ডাটাবেজের ব্যাকআপ সংকুচিত ও AES-256-GCM দিয়ে এনক্রিপ্ট করে নির্ধারিত প্রশাসনিক Google Drive-এ পাঠানো হয়। এটি প্রত্যেক ব্যবহারকারীর ব্যক্তিগত Drive-এ স্বয়ংক্রিয় ব্যাকআপ নয়।

৩. তথ্য ব্যবহারের উদ্দেশ্য

অ্যাকাউন্ট তৈরি, লগইন ও অ্যাকাউন্ট পুনরুদ্ধার;

বেতন, হাজিরা, ওভারটাইম, পে-স্লিপ, রিপোর্ট ও ব্যক্তিগত হিসাবের সুবিধা দেওয়া;

ডিভাইস ও সার্ভারের মধ্যে প্রয়োজনীয় তথ্য সিঙ্ক এবং ব্যাকআপ;

ব্যবহারকারীর অনুরোধে নোটিফিকেশন, নামাজের সময় ও অবস্থানভিত্তিক সুবিধা দেওয়া;

সেবা সচল রাখা, ত্রুটি/অপব্যবহার শনাক্ত করা এবং নিরাপত্তা বজায় রাখা।

৪. তৃতীয় পক্ষের সেবা

সেবা চালাতে প্রয়োজন অনুযায়ী Render, Neon, Google Drive/Google OAuth, Firebase এবং অবস্থান বা নামাজের সময় নির্ণয়ে ব্যবহৃত বাহ্যিক API-তে সীমিত প্রযুক্তিগত তথ্য পাঠানো হতে পারে। Google Drive সংযোগ কেবল প্রশাসনিক ব্যাকআপ ব্যবস্থার অনুমোদিত Google অ্যাকাউন্টের জন্য প্রযোজ্য। এসব প্রতিষ্ঠানের নিজস্ব গোপনীয়তা নীতি ও শর্তও প্রযোজ্য হতে পারে।

৫. তথ্য বিক্রি ও প্রকাশ

Smart Salary ব্যবহারকারীর ব্যক্তিগত বেতন বা প্রোফাইল তথ্য বিক্রি করার উদ্দেশ্যে তৈরি নয়। সেবা পরিচালনা, ব্যবহারকারীর নির্দেশ, আইনগত বাধ্যবাধকতা বা নিরাপত্তা রক্ষার প্রয়োজন ছাড়া ব্যক্তিগত তথ্য প্রকাশ করা হয় না। অনুমোদিত প্রশাসনিক অ্যাক্সেস সীমিত রাখার ব্যবস্থা রয়েছে; তবে কোনো অনলাইন ব্যবস্থা শতভাগ ঝুঁকিমুক্ত নয়।

৬. নিরাপত্তা ও গুরুত্বপূর্ণ সীমাবদ্ধতা

সার্ভার-সাইড সুরক্ষা, অ্যাক্সেস নিয়ন্ত্রণ এবং ব্যাকআপ এনক্রিপশনের ব্যবস্থা ব্যবহৃত হয়। তবে অ্যাপের কিছু অফলাইন লগইন/প্রোফাইল তথ্য ডিভাইসের স্থানীয় স্টোরেজে থাকে; সব স্থানীয় তথ্য client-side encryption দিয়ে সুরক্ষিত—এমন নিশ্চয়তা দেওয়া হয় না। ফোনে স্ক্রিন লক ব্যবহার করুন, অ্যাপ/ডিভাইস আপডেট রাখুন এবং পাসওয়ার্ড বা OTP কারও সঙ্গে শেয়ার করবেন না। শেয়ার করা/পাবলিক ডিভাইসে সংবেদনশীল তথ্য সংরক্ষণ করবেন না।

৭. সংরক্ষণ ও মুছে ফেলার অনুরোধ

তথ্য সেবা দেওয়ার প্রয়োজন, অ্যাকাউন্ট সচল থাকা, ব্যাকআপ নীতি এবং প্রযোজ্য আইন অনুযায়ী সংরক্ষিত হতে পারে। অ্যাকাউন্ট বা ব্যক্তিগত তথ্য মুছে ফেলার অনুরোধ জানাতে নিচের WhatsApp সহায়তা লিংকে যোগাযোগ করুন। পরিচয় যাচাই এবং আইনগত/নিরাপত্তাজনিত প্রয়োজনীয়তা বিবেচনা করে অনুরোধ পর্যালোচনা করা হবে। ফোনের স্থানীয় কপি ও ডাউনলোড করা ব্যাকআপ আলাদাভাবে ডিভাইস থেকে মুছতে হতে পারে।

৮. শিশুদের গোপনীয়তা

Smart Salary সাধারণ বেতন ও ব্যক্তিগত হিসাব ব্যবস্থাপনার অ্যাপ; এটি শিশুদের লক্ষ্য করে তৈরি নয়।

৯. নীতির পরিবর্তন

সেবা বা আইনগত প্রয়োজন বদলালে এই নীতি হালনাগাদ হতে পারে। পরিবর্তিত নীতির কার্যকর তারিখ এই পৃষ্ঠায় দেখানো হবে।

১০. যোগাযোগ

গোপনীয়তা, তথ্য দেখা/সংশোধন বা মুছে ফেলার অনুরোধ: WhatsApp সহায়তা। অ্যাপ পরিচালনা: আব্দুর রহিম খান (রনি)।

English summary

Smart Salary processes account/profile details, salary and attendance records, user-added documents/photos, local app data, optional location data for prayer-time features, and notification/device tokens where enabled. Data may be stored on the device and, when sync is used, on hosted application/database infrastructure (Render and Neon). Optional local snapshots remain on the device. If the administrator enables central Google Drive backups, database snapshots are compressed and encrypted using AES-256-GCM before upload to the administrator's Drive; this is not each user's personal Drive backup.

Data is used to provide app features, account access, sync, backup, notifications, security and support. Relevant service providers (including hosting, database, Google, Firebase and external time/location APIs) may process limited data to provide their services. Personal salary/profile data is not sold. Some offline credentials/profile information may be stored in device-local storage and is not guaranteed to be client-side encrypted. Users can request account/data deletion through WhatsApp support. Device-local copies and downloaded backups may need to be deleted separately.
""".trimIndent()

internal val TERMS_OFFLINE_TEXT = """
ব্যবহারের শর্ত · Terms of Service

Smart Salary App · কার্যকর হওয়ার তারিখ: ১৩ ডিসেম্বর ২০২৬

Smart Salary হলো ব্যক্তিগত বেতন, হাজিরা ও হিসাব সংরক্ষণ/গণনার সহায়ক অ্যাপ। অ্যাপ ব্যবহার করলে নিচের শর্তগুলো প্রযোজ্য হবে।

১. গ্রহণযোগ্য ব্যবহার

আপনি কেবল নিজের বা যথাযথ অনুমতি পাওয়া তথ্য যোগ করবেন। অন্যের অ্যাকাউন্টে অননুমোদিত প্রবেশ, তথ্য চুরি/পরিবর্তন, সেবা বিঘ্নিত করা, ক্ষতিকর কোড ছড়ানো বা আইনবিরোধী কাজে অ্যাপ ব্যবহার করা যাবে না।

২. অ্যাকাউন্টের দায়িত্ব

আপনার লগইন তথ্য, পাসওয়ার্ড, ডিভাইস এবং অ্যাকাউন্টে করা কার্যকলাপের নিরাপত্তা আপনার দায়িত্ব। সন্দেহজনক প্রবেশ বা অ্যাকাউন্ট হারানোর ঘটনা দ্রুত WhatsApp সহায়তায় জানান। অ্যাডমিন সুবিধা কেবল অনুমোদিত ব্যক্তির জন্য।

৩. তথ্যের নির্ভুলতা ও হিসাব

বেতন, হাজিরা, ওভারটাইম, ছুটি, বোনাস, কর্তন ও পে-স্লিপের ফলাফল আপনার দেওয়া তথ্য এবং নির্বাচিত সেটিংস/সূত্রের ওপর নির্ভর করে। নিয়োগকর্তার payroll system, HR record বা সরকারি হিসাবের সঙ্গে মিলিয়ে যাচাই না করে অ্যাপের ফলাফলকে চূড়ান্ত বেতন-প্রমাণ, আইনি/কর পরামর্শ বা নিয়োগকর্তার অনুমোদিত নথি হিসেবে ব্যবহার করবেন না। ভুল ইনপুট বা ভুল সেটিংস থেকে ভুল ফল হতে পারে।

৪. ব্যাকআপ ও ডিভাইস

স্থানীয় ব্যাকআপ, সার্ভার সিঙ্ক ও কেন্দ্রীয় Google Drive ব্যাকআপের প্রাপ্যতা নেটওয়ার্ক, ডিভাইসের অনুমতি, অ্যাকাউন্ট সংযোগ, সার্ভার ও তৃতীয় পক্ষের সেবার ওপর নির্ভর করে। Deploy সফল হওয়া মানেই প্রতিটি ব্যাকআপ সফল—এমন নয়। গুরুত্বপূর্ণ হিসাবের বিকল্প কপি রাখুন এবং ব্যাকআপের সফলতার অবস্থা যাচাই করুন।

৫. অবস্থান ও ধর্মীয় সময়সূচী

GPS-ভিত্তিক অবস্থান ঐচ্ছিক। নামাজের সময়, সূর্যোদয়/সূর্যাস্ত বা হিজরি তারিখ গণনা বাহ্যিক তথ্য, নির্বাচিত গণনা পদ্ধতি ও স্থানীয় চাঁদ দেখার ঘোষণার সঙ্গে ভিন্ন হতে পারে। ধর্মীয় আমল বা স্থানীয় কর্তৃপক্ষের সময়সূচির ক্ষেত্রে নির্ভরযোগ্য স্থানীয় উৎসের সঙ্গে মিলিয়ে নিন।

৬. মেধাস্বত্ব ও সীমিত অনুমতি

Smart Salary-এর নাম, নকশা, সফটওয়্যার ও নিজস্ব উপকরণ পরিচালকের/প্রযোজ্য অধিকারধারীর সম্পত্তি। এই শর্ত মেনে ব্যক্তিগত ও বৈধ ব্যবহারের জন্য অ্যাপ ব্যবহারের সীমিত, প্রত্যাহারযোগ্য, অ-একচেটিয়া অনুমতি দেওয়া হয়। অনুমতি ছাড়া অ্যাপ বা এর অংশ পুনর্বিক্রি, অননুমোদিত পরিবর্তন, কপি বা বিতরণ করা যাবে না; প্রযোজ্য ওপেন-সোর্স লাইসেন্সের অধিকার অক্ষুণ্ণ থাকবে।

৭. তৃতীয় পক্ষ ও সেবা পরিবর্তন

হোস্টিং, ডাটাবেজ, Google Drive, নোটিফিকেশন, অবস্থান ও অন্যান্য সংযুক্ত সেবা তৃতীয় পক্ষ পরিচালনা করে। তাদের সেবা/নীতির পরিবর্তন, রক্ষণাবেক্ষণ, নেটওয়ার্ক সমস্যা বা অনিবার্য কারণে কিছু সুবিধা সাময়িকভাবে অনুপলব্ধ হতে পারে। নিরাপত্তা বা উন্নয়নের প্রয়োজনে অ্যাপের বৈশিষ্ট্য পরিবর্তিত হতে পারে।

৮. ওয়ারেন্টি ও দায়ের সীমা

প্রযোজ্য আইনে যতটুকু অনুমোদিত, অ্যাপটি “যেমন আছে” এবং “যতটুকু উপলব্ধ” ভিত্তিতে দেওয়া হয়। নিরবচ্ছিন্ন সেবা, ত্রুটিমুক্ত হিসাব, সব ডিভাইসে সামঞ্জস্য বা কোনো তথ্য হারাবে না—এমন নিশ্চয়তা দেওয়া হয় না। অ্যাপের ফলাফল যাচাই, নিয়মিত ব্যাকআপ এবং গুরুত্বপূর্ণ সিদ্ধান্তের আগে মূল নথির সঙ্গে মিলিয়ে নেওয়ার দায়িত্ব ব্যবহারকারীর। আইনত বাদ দেওয়া যায় না এমন দায় এই শর্তে বাদ দেওয়া হচ্ছে না।

৯. স্থগিতকরণ ও সমাপ্তি

শর্ত ভঙ্গ, নিরাপত্তা ঝুঁকি, অপব্যবহার বা আইনগত বাধ্যবাধকতার ক্ষেত্রে অ্যাক্সেস সীমিত/স্থগিত করা হতে পারে। ব্যবহার বন্ধ করতে পারেন; অ্যাকাউন্ট/তথ্য মুছে ফেলার জন্য Privacy Policy-তে দেওয়া যোগাযোগপথ অনুসরণ করুন।

১০. শর্তের পরিবর্তন ও আইন

প্রয়োজনে এই শর্ত হালনাগাদ হবে; নতুন কার্যকর তারিখ পৃষ্ঠায় দেখানো হবে। বাংলাদেশের প্রযোজ্য আইন অনুযায়ী শর্তগুলো ব্যাখ্যা করা হবে, তবে বাধ্যতামূলক ভোক্তা/ব্যবহারকারী অধিকার অক্ষুণ্ণ থাকবে।

১১. যোগাযোগ

সহায়তা ও শর্তসংক্রান্ত প্রশ্ন: WhatsApp সহায়তা। পরিচালনা: আব্দুর রহিম খান (রনি)।

১২. ফন্ট লাইসেন্স ও কপিরাইট প্রমাণ

Smart Salary অ্যাপে ব্যবহৃত বাংলা UI ফন্ট: Noto Sans Bengali Variable, version 3.011। ফন্টের কপিরাইট The Noto Project Authors-এর; এটি কপিরাইটমুক্ত নয়। তবে অধিকারধারীরা ফন্টটি SIL Open Font License (OFL), Version 1.1-এর অধীনে প্রকাশ করেছেন। এই লাইসেন্স অনুযায়ী ফন্ট সফটওয়্যার অ্যাপ্লিকেশনের সঙ্গে embed, bundle ও redistribute করা যায়, যদি প্রতিটি কপির সঙ্গে কপিরাইট নোটিশ ও সম্পূর্ণ লাইসেন্স রাখা হয়। ফন্ট ফাইলটি আলাদাভাবে বিক্রি করা যাবে না।

কপিরাইট নোটিশ: Copyright 2025 The Noto Project Authors (https://github.com/notofonts/bengali). ডিজাইন/উন্নয়ন: Universal Thirst ehf; designer credits are listed in the upstream font metadata.

লাইসেন্স: SIL Open Font License 1.1 · উৎস: Google Fonts / notofonts/bengali · সংস্করণ: Noto Sans Bengali 3.011 · যাচাই: ১৭ ডিসেম্বর ২০২৬।

মূল প্রমাণ: Google Fonts-এর Noto Sans Bengali license directory, Noto Bengali upstream repository, এবং SIL OFL 1.1 license information। অ্যাপের Android bundle-এ ফন্টের সঙ্গে সম্পূর্ণ OFL.txt ফাইলও রাখা হয়।

সম্পূর্ণ SIL Open Font License 1.1 দেখুন

Copyright 2022 The Noto Project Authors (https://github.com/notofonts/bengali)

This Font Software is licensed under the SIL Open Font License, Version 1.1.

This license is copied below, and is also available with a FAQ at:

https://scripts.sil.org/OFL

-----------------------------------------------------------

SIL OPEN FONT LICENSE Version 1.1 - 26 February 2007

-----------------------------------------------------------

PREAMBLE

The goals of the Open Font License (OFL) are to stimulate worldwide

development of collaborative font projects, to support the font creation

efforts of academic and linguistic communities, and to provide a free and

open framework in which fonts may be shared and improved in partnership

with others.

The OFL allows the licensed fonts to be used, studied, modified and

redistributed freely as long as they are not sold by themselves. The

fonts, including any derivative works, can be bundled, embedded,

redistributed and/or sold with any software provided that any reserved

names are not used by derivative works. The fonts and derivatives,

however, cannot be released under any other type of license. The

requirement for fonts to remain under this license does not apply

to any document created using the fonts or their derivatives.

DEFINITIONS

"Font Software" refers to the set of files released by the Copyright

Holder(s) under this license and clearly marked as such. This may

include source files, build scripts and documentation.

"Reserved Font Name" refers to any names specified as such after the

copyright statement(s).

"Original Version" refers to the collection of Font Software components as

distributed by the Copyright Holder(s).

"Modified Version" refers to any derivative made by adding to, deleting,

or substituting -- in part or in whole -- any of the components of the

Original Version, by changing formats or by porting the Font Software to a

new environment.

"Author" refers to any designer, engineer, programmer, technical

writer or other person who contributed to the Font Software.

PERMISSION & CONDITIONS

Permission is hereby granted, free of charge, to any person obtaining

a copy of the Font Software, to use, study, copy, merge, embed, modify,

redistribute, and sell modified and unmodified copies of the Font

Software, subject to the following conditions:

1) Neither the Font Software nor any of its individual components,

in Original or Modified Versions, may be sold by itself.

2) Original or Modified Versions of the Font Software may be bundled,

redistributed and/or sold with any software, provided that each copy

contains the above copyright notice and this license. These can be

included either as stand-alone text files, human-readable headers or

in the appropriate machine-readable metadata fields within text or

binary files as long as those fields can be easily viewed by the user.

3) No Modified Version of the Font Software may use the Reserved Font

Name(s) unless explicit written permission is granted by the corresponding

Copyright Holder. This restriction only applies to the primary font name as

presented to the users.

4) The name(s) of the Copyright Holder(s) or the Author(s) of the Font

Software shall not be used to promote, endorse or advertise any

Modified Version, except to acknowledge the contribution(s) of the

Copyright Holder(s) and the Author(s) or with their explicit written

permission.

5) The Font Software, modified or unmodified, in part or in whole,

must be distributed entirely under this license, and must not be

distributed under any other license. The requirement for fonts to

remain under this license does not apply to any document created

using the Font Software.

TERMINATION

This license becomes null and void if any of the above conditions are

not met.

DISCLAIMER

THE FONT SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND,

EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO ANY WARRANTIES OF

MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT

OF COPYRIGHT, PATENT, TRADEMARK, OR OTHER RIGHT. IN NO EVENT SHALL THE

COPYRIGHT HOLDER BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY,

INCLUDING ANY GENERAL, SPECIAL, INDIRECT, INCIDENTAL, OR CONSEQUENTIAL

DAMAGES, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING

FROM, OUT OF THE USE OR INABILITY TO USE THE FONT SOFTWARE OR FROM

OTHER DEALINGS IN THE FONT SOFTWARE.

English summary

Smart Salary is a personal salary, attendance and record-keeping tool. You are responsible for accurate entries, protecting your account/device, and using the app lawfully. Calculations depend on user-provided data and settings and must be checked against employer/payroll records; the app is not legal, tax or payroll advice and is not an employer-issued proof of salary.

Backups and sync depend on device permissions, connectivity, account authorization and third-party services. Verify backup completion and keep independent copies of important records. GPS is optional. Prayer times and Hijri dates may differ from local religious authorities; confirm locally where accuracy is important. The app is provided as available, subject to applicable law; uninterrupted service and error-free calculations are not guaranteed. Questions and account/data requests: WhatsApp support.
""".trimIndent()
