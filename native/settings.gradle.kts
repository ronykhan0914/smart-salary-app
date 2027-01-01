pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS); repositories { google(); mavenCentral() } }
rootProject.name = "SmartSalaryNative"
// বিদ্যমান যৌথ অ্যাপ (:app) অক্ষত ও চলমান থাকে যতক্ষণ না ফিচার ভাগ সম্পূর্ণ হয়।
// Batch 1 (2027-01-01 মালিকের সিদ্ধান্ত): দুটি আলাদা অ্যাপের খোলস + shared brand মডিউল।
include(":app")
include(":core-brand")
include(":app-smartsalary")
include(":app-taqwa")
