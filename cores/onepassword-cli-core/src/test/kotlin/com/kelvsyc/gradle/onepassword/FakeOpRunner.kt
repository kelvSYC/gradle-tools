package com.kelvsyc.gradle.onepassword

import java.util.Collections

/** A scripted response of [FakeOpRunner]: the arguments and standard input of a call give its result. */
internal typealias OpResponse = (args: List<String>, stdin: String?) -> OpResult

/**
 * Test [OpRunner] that records every call and answers with a response scripted per subcommand (the first argument).
 */
internal class FakeOpRunner : OpRunner {
    private val responses = mutableMapOf<String, OpResponse>()

    /** Every call's arguments, in order. */
    val calls: MutableList<List<String>> = Collections.synchronizedList(mutableListOf())

    fun on(subcommand: String, response: OpResponse): FakeOpRunner = apply { responses[subcommand] = response }

    fun callsOf(subcommand: String): List<List<String>> = synchronized(calls) { calls.filter { it.first() == subcommand } }

    override fun run(args: List<String>, stdin: String?): OpResult {
        calls += args
        val response = checkNotNull(responses[args.first()]) { "No response scripted for op ${args.first()}" }
        return response(args, stdin)
    }

    companion object {
        private val placeholder = Regex("""\{\{ (\S+) }}""")

        /** Answers `op inject` by replacing each `{{ reference }}` of the template with its value. */
        fun injecting(values: Map<String, String>): OpResponse = { _, stdin ->
            OpResult(0, placeholder.replace(checkNotNull(stdin)) { values.getValue(it.groupValues[1]) }, "")
        }

        /** Answers `op item get <item> ...` with the JSON scripted for the item, or exit 1 for an unknown item. */
        fun items(json: Map<String, String>): OpResponse = { args, _ ->
            val item = args[2]
            json[item]?.let { OpResult(0, it, "") }
                ?: OpResult(1, "", "[ERROR] 2026/12/10 10:00:00 \"$item\" isn't an item in the \"${args[4]}\" vault. " +
                    "Specify the item with its UUID, name, or domain.")
        }

        /**
         * Answers `op item get <item> ...` with the JSON scripted for the item, or exit 1 with [stderr], a failure other
         * than "not found", for any other item.
         */
        fun itemsOrFailing(json: Map<String, String>, stderr: String): OpResponse = { args, _ ->
            json[args[2]]?.let { OpResult(0, it, "") } ?: OpResult(1, "", stderr)
        }

        fun result(exitCode: Int, stderr: String = ""): OpResponse = { _, _ -> OpResult(exitCode, "", stderr) }

        /** Item JSON as `op item get --format json` prints it, with one field per label. */
        fun itemJson(title: String, vault: String, fields: Map<String, String>): String {
            val fieldsJson = fields.entries.joinToString(",") { (label, value) ->
                """{"id":"$label","type":"CONCEALED","label":"$label","value":"$value"}"""
            }
            return """{"id":"id-$title","title":"$title","vault":{"id":"v1","name":"$vault"},""" +
                """"category":"LOGIN","fields":[$fieldsJson]}"""
        }
    }
}
