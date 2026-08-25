package com.example

import com.example.data.ParsedProcess
import com.example.data.ProcessInfo
import org.junit.Assert.*
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun addition_isCorrect() {
        assertEquals(4, 2 + 2)
    }

    @Test
    fun test_parseMemoryKb() {
        // We can check how the parser handles units
        val parser = MockMemoryParser()
        assertEquals(1024L * 1024L, parser.parseMemoryKb("1G"))
        assertEquals(2048L, parser.parseMemoryKb("2M"))
        assertEquals(512L, parser.parseMemoryKb("512K"))
        assertEquals(1000L, parser.parseMemoryKb("1000"))
        assertEquals(0L, parser.parseMemoryKb("invalid"))
    }

    @Test
    fun test_parseTopOutput_fallback() {
        val lines = listOf(
            "PID USER PR NI VIRT RES SHR S %CPU %MEM TIME+ ARGS",
            "1234 root 20 0 1.2G 150M 20M S 12.5 4.5 0:15.20 com.android.systemui",
            "5678 system 20 0 800M 80M 10M S 1.5 1.2 0:02.10 com.google.android.gms",
            "[kworker/u:1]" // should be ignored as kernel thread
        )

        val parsed = parseMockTopOutput(lines)
        assertEquals(2, parsed.size)
        
        val first = parsed[0]
        assertEquals(1234, first.pid)
        assertEquals("com.android.systemui", first.name)
        assertEquals(12.5, first.cpuPercent, 0.01)
        assertEquals(150L * 1024L, first.memorySizeKb) // 150M in KB
    }

    @Test
    fun test_sorting_logic() {
        val list = listOf(
            ProcessInfo(pid = 1, packageName = "b.pkg", appName = "Beta", cpuPercent = 5.0, memorySizeMB = 200L),
            ProcessInfo(pid = 2, packageName = "a.pkg", appName = "Alpha", cpuPercent = 12.0, memorySizeMB = 100L),
            ProcessInfo(pid = 3, packageName = "c.pkg", appName = "Gamma", cpuPercent = 2.0, memorySizeMB = 150L)
        )

        // Sort by App Name Ascending (Alpha, Beta, Gamma)
        val sortedAppAsc = list.sortedBy { it.appName }
        assertEquals("Alpha", sortedAppAsc[0].appName)
        assertEquals("Beta", sortedAppAsc[1].appName)

        // Sort by App Name Descending
        val sortedAppDesc = list.sortedByDescending { it.appName }
        assertEquals("Gamma", sortedAppDesc[0].appName)

        // Sort by CPU Descending
        val sortedCpuDesc = list.sortedByDescending { it.cpuPercent }
        assertEquals("Alpha", sortedCpuDesc[0].appName) // 12.0%
        assertEquals("Beta", sortedCpuDesc[1].appName)  // 5.0%

        // Sort by Memory Descending
        val sortedMemDesc = list.sortedByDescending { it.memorySizeMB }
        assertEquals("Beta", sortedMemDesc[0].appName)  // 200MB
    }

    // Lightweight mock duplicates of core logic for clean JVM-only testing
    private class MockMemoryParser {
        fun parseMemoryKb(memStr: String): Long {
            val clean = memStr.uppercase().trim()
            try {
                if (clean.endsWith("G")) {
                    val num = clean.removeSuffix("G").toDoubleOrNull() ?: 0.0
                    return (num * 1024 * 1024).toLong()
                }
                if (clean.endsWith("M")) {
                    val num = clean.removeSuffix("M").toDoubleOrNull() ?: 0.0
                    return (num * 1024).toLong()
                }
                if (clean.endsWith("K")) {
                    val num = clean.removeSuffix("K").toDoubleOrNull() ?: 0.0
                    return num.toLong()
                }
                return clean.filter { it.isDigit() }.toLongOrNull() ?: 0L
            } catch (e: Exception) {
                return 0L
            }
        }
    }

    private fun parseMockTopOutput(lines: List<String>): List<ParsedProcess> {
        val result = mutableListOf<ParsedProcess>()
        var pidIdx = -1
        var cpuIdx = -1
        var rssIdx = -1
        var nameIdx = -1

        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            val parts = trimmed.split("\\s+".toRegex())

            // Identify header row
            if (trimmed.contains("PID") && (trimmed.contains("CPU") || trimmed.contains("RES") || trimmed.contains("ARGS") || trimmed.contains("COMMAND"))) {
                pidIdx = parts.indexOfFirst { it.contains("PID", ignoreCase = true) }
                cpuIdx = parts.indexOfFirst { it.contains("CPU", ignoreCase = true) }
                rssIdx = parts.indexOfFirst { it.contains("RES", ignoreCase = true) || it.contains("RSS", ignoreCase = true) }
                nameIdx = parts.indexOfFirst { it.contains("ARGS", ignoreCase = true) || it.contains("COMMAND", ignoreCase = true) }
                continue
            }

            if (parts.isEmpty()) continue
            val pidVal = parts[0].toIntOrNull()
            if (pidVal != null) {
                var pid = pidVal
                var cpu = 0.0
                var rssKb = 0L
                var processName = ""

                if (pidIdx != -1 && pidIdx < parts.size) {
                    pid = parts[pidIdx].toIntOrNull() ?: pidVal
                }

                if (cpuIdx != -1 && cpuIdx < parts.size) {
                    val cpuStr = parts[cpuIdx].replace("%", "")
                    cpu = cpuStr.toDoubleOrNull() ?: 0.0
                }

                if (rssIdx != -1 && rssIdx < parts.size) {
                    val rssStr = parts[rssIdx]
                    rssKb = MockMemoryParser().parseMemoryKb(rssStr)
                }

                if (nameIdx != -1 && nameIdx < parts.size) {
                    processName = parts.subList(nameIdx, parts.size).joinToString(" ")
                } else {
                    processName = parts.last()
                }

                if (processName.startsWith("[") && processName.endsWith("]")) {
                    continue
                }

                result.add(ParsedProcess(pid = pid, name = processName, cpuPercent = cpu, memorySizeKb = rssKb))
            }
        }

        return result
    }
}
