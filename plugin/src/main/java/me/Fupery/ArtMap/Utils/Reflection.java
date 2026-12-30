package me.Fupery.ArtMap.Utils;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Arrays;

import org.bukkit.Bukkit;
import org.bukkit.map.MapView;

public class Reflection {

    public static final String NMS;

    static {
        String prefix = Bukkit.getServer().getClass().getPackage().getName();
        if (prefix.equals("org.bukkit.craftbukkit") || !prefix.contains(".v")) {
            NMS = "net.minecraft.server";
        } else {
            NMS = prefix.replace("org.bukkit.craftbukkit", "net.minecraft.server");
        }
    }

    public Object getField(Object obj, String fieldName)
            throws NoSuchFieldException, IllegalAccessException {
        Field field;
        try {
            field = obj.getClass().getDeclaredField(fieldName);
            field.setAccessible(true);
        } catch (NoSuchFieldException e) {
            throw new NoSuchFieldException(String.format("Field '%s' could not be found in '%s'. Fields found: {%s}",
                    fieldName, obj.getClass().getName(), Arrays.asList(obj.getClass().getDeclaredFields())));
        }
        return field.get(obj);
    }

    public Object getSuperField(Object obj, String fieldName) throws NoSuchFieldException, IllegalAccessException {
        Field field;
        try {
            field = obj.getClass().getSuperclass().getDeclaredField(fieldName);
            field.setAccessible(true);
        } catch (NoSuchFieldException e) {
            throw new NoSuchFieldException(String.format("Field '%s' could not be found in '%s'. Fields found: {%s}",
                    fieldName, obj.getClass().getName(), Arrays.asList(obj.getClass().getDeclaredFields())));
        }
        return field.get(obj);
    }

    public void setField(Object obj, String fieldName, Object value)
            throws NoSuchFieldException, IllegalAccessException {
        Field field;
        try {
            field = obj.getClass().getDeclaredField(fieldName);
            field.setAccessible(true);
        } catch (NoSuchFieldException e) {
            throw new NoSuchFieldException(String.format("Field '%s' could not be found in '%s'. Fields found: [%s]",
                    fieldName, obj.getClass().getName(), Arrays.asList(obj.getClass().getDeclaredFields())));
        }
        field.set(obj, value);
    }

    public Object invokeMethod(Object obj, String methodName)
            throws NoSuchMethodException, InvocationTargetException, IllegalAccessException {
        Method method;
        try {
            method = obj.getClass().getDeclaredMethod(methodName);
            method.setAccessible(true);
        } catch (NoSuchMethodException e) {
            throw new NoSuchMethodException(String.format("Method '%s' could not be found in '%s'. Methods found: [%s]",
                    methodName, obj.getClass().getName(), Arrays.asList(obj.getClass().getDeclaredMethods())));
        }
        return method.invoke(obj);
    }

    public Object invokeMethod(Object obj, String methodName, Object... parameters)
            throws NoSuchMethodException, InvocationTargetException, IllegalAccessException {
        Method method;
        Class<?>[] parameterTypes = new Class[parameters.length];
        for (int i = 0; i < parameters.length; i++) {
            parameterTypes[i] = parameters[i].getClass();
        }
        try {
            method = obj.getClass().getDeclaredMethod(methodName, parameterTypes);
            method.setAccessible(true);
        } catch (NoSuchMethodException e) {
            throw new NoSuchMethodException(String.format("Method '%s' could not be found in '%s'. Methods found: [%s]",
                    methodName, obj.getClass().getName(), Arrays.asList(obj.getClass().getDeclaredMethods())));
        }
        return method.invoke(obj, parameters);
    }

    public Object invokeStaticMethod(String className, String methodName, Object... params)
            throws Exception {
        Class<?> obj = Class.forName(NMS + "." + className);

        Class<?>[] paramTypes = new Class[params.length];
        for (int i = 0; i < params.length; i++) paramTypes[i] = params[i].getClass();

        Method method;
        try {
            method = obj.getDeclaredMethod(methodName, paramTypes);
            method.setAccessible(true);
        } catch (NoSuchMethodException e) {
            throw new Exception(String.format("Method '%s' could not be found in '%s'. Methods found: [%s]",
                    methodName, obj.getName(), Arrays.asList(obj.getMethods())), e);
        }
        return method.invoke(null, params);
    }

    public byte[] getMap(MapView mapView) {
        if (mapView == null) {
            throw new IllegalStateException("Unavailable map pixels. Refusing to substitute blank data.");
        }
        byte[] colors;

        try {
            Object worldMap = getField(mapView, "worldMap");
            try {
                colors = (byte[]) getField(worldMap, "colors");
            } catch (NoSuchFieldException e) {
                //Then we must be on 1.17+
                colors = (byte[]) getField(worldMap, "g");
            }
        } catch (NoSuchFieldException | SecurityException
                 | IllegalArgumentException | IllegalAccessException e) {
            colors = null;
        }
        if (colors == null) {
            throw new IllegalStateException("Unavailable map pixels. Refusing to substitute blank data.");
        }
        return colors;
    }

    public void setWorldMap(MapView mapView, byte[] colors) throws NoSuchFieldException, IllegalAccessException {
        if (mapView == null || colors == null) {
            return;
        }
        mapView.setCenterX(-999999);
        mapView.setCenterZ(-999999);

        Object worldMap = getField(mapView, "worldMap");
        byte[] existingColors = null;
        String colorsField = "colors";
        try {
            existingColors = (byte[]) getField(worldMap, "colors");
        } catch (NoSuchFieldException e) {
            colorsField = "g";
            existingColors = (byte[]) getField(worldMap, "g");
        }

        if (existingColors != null && existingColors.length == 16384 && colors.length == 16384) {
            // Copy in-place so existing array references stay valid and shared buffers never alias
            System.arraycopy(colors, 0, existingColors, 0, 16384);
        } else {
            byte[] copy = Arrays.copyOf(colors, 16384);
            setField(worldMap, colorsField, copy);
        }

        mapView.setScale(MapView.Scale.FARTHEST);
        markWorldMapDirty(worldMap);
    }

    private void markWorldMapDirty(Object worldMap) {
        if (worldMap == null) {
            return;
        }
        // 1. Mark full 128x128 pixel bounds dirty so viewers receive updated pixels
        invokeHierarchyMethod(worldMap, "setColorsDirty", new Class<?>[]{int.class, int.class}, 0, 0);
        invokeHierarchyMethod(worldMap, "setColorsDirty", new Class<?>[]{int.class, int.class}, 127, 127);

        // 2. Mark SavedData dirty so Minecraft flushes map_<id>.dat to disk on save & restart!
        if (!invokeHierarchyMethod(worldMap, "setDirty", new Class<?>[]{})) {
            if (!invokeHierarchyMethod(worldMap, "setDirty", new Class<?>[]{boolean.class}, true)) {
                // Obfuscated Spigot fallback (SavedData#b() -> setDirty())
                invokeHierarchyMethod(worldMap, "b", new Class<?>[]{});
            }
        }
    }

    private boolean invokeHierarchyMethod(Object target, String name, Class<?>[] paramTypes, Object... args) {
        Class<?> cls = target.getClass();
        while (cls != null) {
            try {
                Method m = cls.getDeclaredMethod(name, paramTypes);
                m.setAccessible(true);
                m.invoke(target, args);
                return true;
            } catch (NoSuchMethodException e) {
                cls = cls.getSuperclass();
            } catch (Throwable ignored) {
                return false;
            }
        }
        return false;
    }
}