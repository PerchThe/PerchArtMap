package me.Fupery.ArtMap.api.Utils;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.bukkit.Bukkit;

public final class Reflections {

    private static String OBC_PREFIX = Bukkit.getServer().getClass().getPackage().getName();
    private static String NMS_PREFIX = OBC_PREFIX.contains(".v")
            ? OBC_PREFIX.replace("org.bukkit.craftbukkit", "net.minecraft.server")
            : "net.minecraft.server";

    private static String VERSION = OBC_PREFIX.replace("org.bukkit.craftbukkit", "").replace(".", "");
    private static Pattern MATCH_VARIABLE = Pattern.compile("\\{([^\\}]+)\\}");

    private Reflections() {}

    private static String expandVariables(String name) {
        StringBuffer output = new StringBuffer();
        Matcher matcher = MATCH_VARIABLE.matcher(name);

        while (matcher.find()) {
            String variable = matcher.group(1);
            String replacement;

            if ("nms".equalsIgnoreCase(variable))
                replacement = NMS_PREFIX;
            else if ("obc".equalsIgnoreCase(variable))
                replacement = OBC_PREFIX;
            else if ("version".equalsIgnoreCase(variable))
                replacement = VERSION;
            else
                throw new IllegalArgumentException("Unknown variable: " + variable);

            if (replacement.length() > 0 && matcher.end() < name.length() && name.charAt(matcher.end()) != '.') {
                replacement += ".";
            } else if (replacement.length() == 0 && matcher.end() < name.length() && name.charAt(matcher.end()) == '.') {
                matcher.appendReplacement(output, "");
                continue;
            }

            matcher.appendReplacement(output, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(output);
        return output.toString();
    }

    public static Class<?> getClass(String lookupName) {
        return getCanonicalClass(expandVariables(lookupName));
    }

    private static Class<?> getCanonicalClass(String canonicalName) {
        try {
            return Class.forName(canonicalName);
        } catch (ClassNotFoundException e) {
            throw new IllegalArgumentException("Cannot find " + canonicalName, e);
        }
    }

    // --- Constructor Logic ---

    public static ConstructorInvoker getConstructor(String className, Class<?>... params) {
        return getConstructor(getClass(className), params);
    }

    public static ConstructorInvoker getConstructor(Class<?> clazz, Class<?>... params) {
        for (final Constructor<?> constructor : clazz.getDeclaredConstructors()) {
            if (Arrays.equals(constructor.getParameterTypes(), params)) {
                constructor.setAccessible(true);
                return arguments -> {
                    try { return constructor.newInstance(arguments); }
                    catch (Exception e) { throw new RuntimeException(e); }
                };
            }
        }
        throw new IllegalStateException("Constructor not found for " + clazz);
    }

    // --- Field Logic (Overloads restored) ---

    public static <T> FieldAccessor<T> getField(Class<?> target, String name, Class<T> fieldType) {
        return getField(target, name, fieldType, 0);
    }

    public static <T> FieldAccessor<T> getField(String className, String name, Class<T> fieldType) {
        return getField(getClass(className), name, fieldType, 0);
    }

    public static <T> FieldAccessor<T> getField(Class<?> target, Class<T> fieldType, int index) {
        return getField(target, null, fieldType, index);
    }

    public static <T> FieldAccessor<T> getField(String className, Class<T> fieldType, int index) {
        return getField(getClass(className), fieldType, index);
    }

    public static <T> FieldAccessor<T> getField(Class<?> target, String name, Class<T> fieldType, int index) {
        for (final Field field : target.getDeclaredFields()) {
            if ((name == null || field.getName().equals(name)) && fieldType.isAssignableFrom(field.getType()) && index-- <= 0) {
                field.setAccessible(true);
                return new FieldAccessor<T>() {
                    @Override
                    @SuppressWarnings("unchecked")
                    public T get(Object target) {
                        try { return (T) field.get(target); }
                        catch (IllegalAccessException e) { throw new RuntimeException(e); }
                    }
                    @Override
                    public void set(Object target, Object value) {
                        try { field.set(target, value); }
                        catch (IllegalAccessException e) { throw new RuntimeException(e); }
                    }
                    @Override
                    public boolean hasField(Object target) { return field.getDeclaringClass().isAssignableFrom(target.getClass()); }
                };
            }
        }
        if (target.getSuperclass() != null) return getField(target.getSuperclass(), name, fieldType, index);
        throw new IllegalArgumentException("Cannot find field with type " + fieldType);
    }

    // --- Method Logic ---

    public static MethodInvoker getMethod(String className, String methodName, Class<?>... params) {
        return getTypedMethod(getClass(className), methodName, null, params);
    }

    public static MethodInvoker getMethod(Class<?> clazz, String methodName, Class<?>... params) {
        return getTypedMethod(clazz, methodName, null, params);
    }

    public static MethodInvoker getTypedMethod(Class<?> clazz, String methodName, Class<?> returnType, Class<?>... params) {
        for (final Method method : clazz.getDeclaredMethods()) {
            if ((methodName == null || method.getName().equals(methodName)) &&
                    (returnType == null || method.getReturnType().equals(returnType)) &&
                    Arrays.equals(method.getParameterTypes(), params)) {
                method.setAccessible(true);
                return (target, arguments) -> {
                    try { return method.invoke(target, arguments); }
                    catch (Exception e) { throw new RuntimeException(e); }
                };
            }
        }
        if (clazz.getSuperclass() != null) return getTypedMethod(clazz.getSuperclass(), methodName, returnType, params);
        throw new IllegalStateException("Unable to find method " + methodName);
    }

    // --- Helper Interfaces ---

    public interface ConstructorInvoker { Object invoke(Object... args); }
    public interface MethodInvoker { Object invoke(Object target, Object... args); }
    public interface FieldAccessor<T> { T get(Object target); void set(Object target, Object value); boolean hasField(Object target); }
}