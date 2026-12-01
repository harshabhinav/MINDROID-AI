package ai.mindroid.agent

/**
 * A small GBNF interpreter for tests: parses the subset [PlanGrammar] emits (literals, character
 * classes with ranges and \x escapes, rule references, groups, alternation, ?, *, +, {m,n}) and
 * checks whether a whole string matches. llama.cpp's own parser accepts the same syntax.
 */
class GbnfMatcher(grammar: String) {

    private sealed interface Node
    private data class Lit(val text: String) : Node
    private data class Cls(val negated: Boolean, val ranges: List<CharRange>) : Node
    private data class Ref(val name: String) : Node
    private data class Seq(val items: List<Node>) : Node
    private data class Alt(val options: List<Node>) : Node
    private data class Rep(val node: Node, val min: Int, val max: Int) : Node

    private val rules: Map<String, Node> = grammar.lines().filter { it.isNotBlank() }.associate { line ->
        val name = line.substringBefore("::=").trim()
        name to Parser(line.substringAfter("::=")).parseAlternatives()
    }

    fun matches(input: String): Boolean = input.length in match(rules.getValue("root"), input, 0)

    private fun match(node: Node, input: String, pos: Int): Set<Int> = when (node) {
        is Lit -> if (input.startsWith(node.text, pos)) setOf(pos + node.text.length) else emptySet()
        is Cls -> if (pos < input.length && (node.ranges.any { input[pos] in it } != node.negated)) setOf(pos + 1) else emptySet()
        is Ref -> match(rules[node.name] ?: error("Undefined rule ${node.name}"), input, pos)
        is Seq -> node.items.fold(setOf(pos)) { ends, item -> ends.flatMap { match(item, input, it) }.toSet() }
        is Alt -> node.options.flatMap { match(it, input, pos) }.toSet()
        is Rep -> {
            var frontier = setOf(pos)
            val ends = mutableSetOf<Int>()
            if (node.min == 0) ends += pos
            var count = 0
            while (frontier.isNotEmpty() && count < node.max) {
                frontier = frontier.flatMap { match(node.node, input, it) }.filter { it > pos || node.min > 0 }.toSet()
                count++
                if (count >= node.min) ends += frontier
            }
            ends
        }
    }

    private class Parser(private val src: String) {
        private var i = 0

        fun parseAlternatives(): Node {
            val options = mutableListOf(parseSequence())
            while (peek() == '|') {
                i++
                options += parseSequence()
            }
            return if (options.size == 1) options[0] else Alt(options)
        }

        private fun parseSequence(): Node {
            val items = mutableListOf<Node>()
            while (true) {
                skipSpace()
                val c = src.getOrNull(i) ?: break
                if (c == '|' || c == ')') break
                var item: Node = when (c) {
                    '"' -> parseLiteral()
                    '[' -> parseClass()
                    '(' -> {
                        i++
                        parseAlternatives().also { expect(')') }
                    }
                    else -> Ref(src.substring(i).takeWhile { it.isLetterOrDigit() || it == '-' }.also { i += it.length })
                }
                item = parsePostfix(item)
                items += item
            }
            return if (items.size == 1) items[0] else Seq(items)
        }

        private fun parsePostfix(node: Node): Node = when (src.getOrNull(i)) {
            '?' -> { i++; Rep(node, 0, 1) }
            '*' -> { i++; Rep(node, 0, Int.MAX_VALUE) }
            '+' -> { i++; Rep(node, 1, Int.MAX_VALUE) }
            '{' -> {
                val body = src.substring(i + 1, src.indexOf('}', i))
                i = src.indexOf('}', i) + 1
                val min = body.substringBefore(',').trim().toInt()
                val max = if (',' in body) body.substringAfter(',').trim().ifEmpty { null }?.toInt() ?: Int.MAX_VALUE else min
                Rep(node, min, max)
            }
            else -> node
        }

        private fun parseLiteral(): Node {
            i++
            val out = StringBuilder()
            while (src[i] != '"') out.append(readChar())
            i++
            return Lit(out.toString())
        }

        private fun parseClass(): Node {
            i++
            val negated = src[i] == '^'
            if (negated) i++
            val ranges = mutableListOf<CharRange>()
            while (src[i] != ']') {
                val start = readChar()
                val end = if (src[i] == '-' && src[i + 1] != ']') { i++; readChar() } else start
                ranges += start..end
            }
            i++
            return Cls(negated, ranges)
        }

        private fun readChar(): Char {
            val c = src[i++]
            if (c != '\\') return c
            return when (val e = src[i++]) {
                'x' -> src.substring(i, i + 2).toInt(16).toChar().also { i += 2 }
                'n' -> '\n'
                't' -> '\t'
                else -> e
            }
        }

        private fun skipSpace() {
            while (i < src.length && src[i] == ' ') i++
        }

        private fun peek(): Char? {
            skipSpace()
            return src.getOrNull(i)
        }

        private fun expect(c: Char) {
            skipSpace()
            check(src[i] == c) { "Expected $c at $i in: $src" }
            i++
        }
    }
}
