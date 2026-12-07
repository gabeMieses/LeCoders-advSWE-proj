package com.lecoders.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A parsed command line: the command name, its positional arguments, and its
 * {@code --option value} pairs.
 *
 * <p>Options may appear anywhere and are written {@code --name value} or {@code --name=value}.
 * A bare {@code --} ends option parsing, so later arguments are positional even if they start
 * with {@code --}. Every option takes a value; there are no on/off flags.
 *
 * <p>AI-generated with Claude Code (Opus 5.5); reviewed and tested by Jason Dixon.
 */
public final class CommandLine {

    private final String command;
    private final List<String> arguments;
    private final Map<String, String> options;

    private CommandLine(String command, List<String> arguments, Map<String, String> options) {
        this.command = command;
        this.arguments = Collections.unmodifiableList(arguments);
        this.options = Collections.unmodifiableMap(options);
    }

    /**
     * Parses the program's arguments.
     *
     * @param args the arguments as given to {@code main}
     * @return the parsed command line; the command is empty if none was given
     * @throws UsageException if an option has no value or is given twice
     */
    public static CommandLine parse(String... args) throws UsageException {
        List<String> positional = new ArrayList<>();
        Map<String, String> options = new LinkedHashMap<>();
        boolean optionsEnded = false;
        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            if (optionsEnded || !arg.startsWith("--")) {
                positional.add(arg);
            } else if ("--".equals(arg)) {
                optionsEnded = true;
            } else {
                String name = arg.substring(2);
                String value;
                int equals = name.indexOf('=');
                if (equals >= 0) {
                    value = name.substring(equals + 1);
                    name = name.substring(0, equals);
                } else if (i + 1 < args.length) {
                    i++;
                    value = args[i];
                } else {
                    throw new UsageException("option --" + name + " needs a value");
                }
                if (options.put(name, value) != null) {
                    throw new UsageException("option --" + name + " is given more than once");
                }
            }
        }
        String command = positional.isEmpty() ? "" : positional.remove(0);
        return new CommandLine(command, positional, options);
    }

    /**
     * Returns the command name, such as {@code create}.
     *
     * @return the command, or an empty string if none was given
     */
    public String command() {
        return command;
    }

    /**
     * Returns the positional arguments after the command.
     *
     * @return an unmodifiable list
     */
    public List<String> arguments() {
        return arguments;
    }

    /**
     * Returns an option's value.
     *
     * @param name the option name without {@code --}
     * @param fallback the value to use when the option was not given
     * @return the option's value, or {@code fallback}
     */
    public String option(String name, String fallback) {
        return options.getOrDefault(name, fallback);
    }

    /**
     * Checks that only known options were given.
     *
     * @param allowed the option names this command accepts
     * @throws UsageException naming the first option that is not allowed
     */
    public void requireOnlyOptions(Set<String> allowed) throws UsageException {
        for (String name : options.keySet()) {
            if (!allowed.contains(name)) {
                throw new UsageException("unknown option --" + name + " for command '"
                        + command + "'");
            }
        }
    }

    /**
     * Checks how many positional arguments were given.
     *
     * @param min the fewest allowed
     * @param max the most allowed
     * @param usage the command's usage line, shown in the error
     * @throws UsageException if the count is outside {@code min..max}
     */
    public void requireArgumentCount(int min, int max, String usage) throws UsageException {
        if (arguments.size() < min || arguments.size() > max) {
            throw new UsageException("usage: " + usage);
        }
    }
}
