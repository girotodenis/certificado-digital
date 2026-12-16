package com.dsg.nexusmod.certificado.json;

import java.lang.reflect.RecordComponent;
import java.util.Map;

/**
 * Escritor JSON mínimo para os DTOs imutáveis (records), listas e mapas do
 * plugin, sem dependência externa.
 */
public final class JsonWriter {

	private JsonWriter() {
	}

	public static String toJson(Object value) {
		StringBuilder sb = new StringBuilder();
		write(value, sb, 0);
		return sb.toString();
	}

	private static void write(Object value, StringBuilder sb, int indent) {
		if (value == null) {
			sb.append("null");
		} else if (value instanceof String string) {
			appendString(string, sb);
		} else if (value instanceof Number || value instanceof Boolean) {
			sb.append(value);
		} else if (value instanceof Enum<?> enumValue) {
			appendString(enumValue.name(), sb);
		} else if (value instanceof Map<?, ?> map) {
			writeMap(map, sb, indent);
		} else if (value instanceof Iterable<?> iterable) {
			writeIterable(iterable, sb, indent);
		} else if (value.getClass().isRecord()) {
			writeRecord(value, sb, indent);
		} else if (value.getClass().isArray()) {
			writeArray(value, sb, indent);
		} else {
			appendString(String.valueOf(value), sb);
		}
	}

	private static void writeRecord(Object record, StringBuilder sb, int indent) {
		RecordComponent[] components = record.getClass().getRecordComponents();
		sb.append('{');
		for (int i = 0; i < components.length; i++) {
			RecordComponent component = components[i];
			if (i > 0) {
				sb.append(',');
			}
			newline(sb, indent + 1);
			appendString(component.getName(), sb);
			sb.append(": ");
			try {
				write(component.getAccessor().invoke(record), sb, indent + 1);
			} catch (ReflectiveOperationException e) {
				throw new IllegalStateException("Falha ao serializar JSON de " + record.getClass().getName(), e);
			}
		}
		newline(sb, indent);
		sb.append('}');
	}

	private static void writeMap(Map<?, ?> map, StringBuilder sb, int indent) {
		sb.append('{');
		int i = 0;
		for (Map.Entry<?, ?> entry : map.entrySet()) {
			if (i++ > 0) {
				sb.append(',');
			}
			newline(sb, indent + 1);
			appendString(String.valueOf(entry.getKey()), sb);
			sb.append(": ");
			write(entry.getValue(), sb, indent + 1);
		}
		if (i > 0) {
			newline(sb, indent);
		}
		sb.append('}');
	}

	private static void writeIterable(Iterable<?> iterable, StringBuilder sb, int indent) {
		sb.append('[');
		int i = 0;
		for (Object item : iterable) {
			if (i++ > 0) {
				sb.append(',');
			}
			newline(sb, indent + 1);
			write(item, sb, indent + 1);
		}
		if (i > 0) {
			newline(sb, indent);
		}
		sb.append(']');
	}

	private static void writeArray(Object array, StringBuilder sb, int indent) {
		int length = java.lang.reflect.Array.getLength(array);
		sb.append('[');
		for (int i = 0; i < length; i++) {
			if (i > 0) {
				sb.append(',');
			}
			newline(sb, indent + 1);
			write(java.lang.reflect.Array.get(array, i), sb, indent + 1);
		}
		if (length > 0) {
			newline(sb, indent);
		}
		sb.append(']');
	}

	private static void newline(StringBuilder sb, int indent) {
		sb.append('\n');
		sb.append("  ".repeat(Math.max(0, indent)));
	}

	private static void appendString(String value, StringBuilder sb) {
		sb.append('"');
		for (int i = 0; i < value.length(); i++) {
			char c = value.charAt(i);
			switch (c) {
				case '"' -> sb.append("\\\"");
				case '\\' -> sb.append("\\\\");
				case '\b' -> sb.append("\\b");
				case '\f' -> sb.append("\\f");
				case '\n' -> sb.append("\\n");
				case '\r' -> sb.append("\\r");
				case '\t' -> sb.append("\\t");
				default -> {
					if (c < 0x20) {
						sb.append(String.format("\\u%04x", (int) c));
					} else {
						sb.append(c);
					}
				}
			}
		}
		sb.append('"');
	}
}
