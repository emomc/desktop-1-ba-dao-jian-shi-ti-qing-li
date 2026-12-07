package com.sbclean;

import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 通过反射访问 NMS / CraftBukkit。
 * <p>本插件只在“取尸体里的刀”和“把刀扔出来”这两步需要碰到 NMS，
 * 而且全部做了缓存与容错，取不到时不会误删玩家的刀。</p>
 * <p>注意：CatServer/Forge 生产环境下 Minecraft 自身方法是 SRG 名（func_xxx），
 * 模组自己声明的方法（getBlade/hasBlade）保留原名。</p>
 */
public final class Reflect {

    private static final Map<Class<?>, Method> HANDLE_CACHE = new ConcurrentHashMap<Class<?>, Method>();
    private static final Map<Class<?>, Method> GET_BLADE_CACHE = new ConcurrentHashMap<Class<?>, Method>();
    private static final Map<Class<?>, Method> IS_EMPTY_CACHE = new ConcurrentHashMap<Class<?>, Method>();
    private static final Map<Class<?>, Method> ENTITY_DATA_CACHE = new ConcurrentHashMap<Class<?>, Method>();
    private static final Map<Class<?>, Method> SET_BOOL_CACHE = new ConcurrentHashMap<Class<?>, Method>();

    private static volatile String craftPackage;
    private static volatile Method asBukkitCopy;
    private static volatile boolean asBukkitCopyResolved;

    private Reflect() {
    }

    public static Object getHandle(Entity entity) {
        if (entity == null) {
            return null;
        }
        Method m = HANDLE_CACHE.get(entity.getClass());
        if (m == null) {
            try {
                m = entity.getClass().getMethod("getHandle");
            } catch (Throwable t) {
                return null;
            }
            HANDLE_CACHE.put(entity.getClass(), m);
        }
        try {
            return m.invoke(entity);
        } catch (Throwable t) {
            return null;
        }
    }

    /** 拿真正的 NMS 类名（模组实体的类名就从这里来）。 */
    public static String classNameOf(Entity entity) {
        if (entity == null) {
            return null;
        }
        Object handle = getHandle(entity);
        if (handle != null) {
            return handle.getClass().getName();
        }
        return entity.getClass().getName();
    }

    public static boolean hasBlade(Object handle) {
        if (handle == null) {
            return false;
        }
        try {
            Method m = GET_BLADE_CACHE.get(handle.getClass());
            if (m == null) {
                m = handle.getClass().getMethod("getBlade");
                GET_BLADE_CACHE.put(handle.getClass(), m);
            }
            Object stack = m.invoke(handle);
            return stack != null && !isStackEmpty(stack);
        } catch (Throwable t) {
            return false;
        }
    }

    public static Object readBlade(Object handle) {
        if (handle == null) {
            return null;
        }
        try {
            Method m = GET_BLADE_CACHE.get(handle.getClass());
            if (m == null) {
                m = handle.getClass().getMethod("getBlade");
                GET_BLADE_CACHE.put(handle.getClass(), m);
            }
            return m.invoke(handle);
        } catch (Throwable t) {
            return null;
        }
    }

    /** 清空尸体里的刀，避免删除时模组再掉一次。 */
    public static void clearBlade(Object handle) {
        if (handle == null) {
            return;
        }
        try {
            Class<?> stackClass = Class.forName("net.minecraft.item.ItemStack");
            Object empty = null;
            for (String fieldName : new String[]{"field_190927_a", "EMPTY"}) {
                try {
                    empty = stackClass.getField(fieldName).get(null);
                    break;
                } catch (Throwable ignored) {
                }
            }
            if (empty == null) {
                return;
            }
            Method set = handle.getClass().getMethod("setBlade", stackClass);
            set.invoke(handle, empty);
        } catch (Throwable ignored) {
        }
    }

    public static boolean isStackEmpty(Object stack) {
        if (stack == null) {
            return true;
        }
        try {
            Method m = IS_EMPTY_CACHE.get(stack.getClass());
            if (m == null) {
                try {
                    m = stack.getClass().getMethod("func_190926_b");
                } catch (Throwable t) {
                    m = stack.getClass().getMethod("isEmpty");
                }
                IS_EMPTY_CACHE.put(stack.getClass(), m);
            }
            Object r = m.invoke(stack);
            return r instanceof Boolean && (Boolean) r;
        } catch (Throwable t) {
            return false;
        }
    }

    public static org.bukkit.inventory.ItemStack toBukkit(Object nmsStack) {
        if (nmsStack == null) {
            return null;
        }
        try {
            Method m = resolveAsBukkitCopy();
            if (m == null) {
                return null;
            }
            Object r = m.invoke(null, nmsStack);
            return r instanceof org.bukkit.inventory.ItemStack ? (org.bukkit.inventory.ItemStack) r : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static Method resolveAsBukkitCopy() {
        if (asBukkitCopyResolved) {
            return asBukkitCopy;
        }
        synchronized (Reflect.class) {
            if (asBukkitCopyResolved) {
                return asBukkitCopy;
            }
            try {
                Class<?> cis = Class.forName(craftPackage() + ".inventory.CraftItemStack");
                for (Method m : cis.getMethods()) {
                    if ("asBukkitCopy".equals(m.getName()) && m.getParameterTypes().length == 1
                            && org.bukkit.inventory.ItemStack.class.isAssignableFrom(m.getReturnType())) {
                        asBukkitCopy = m;
                        break;
                    }
                }
            } catch (Throwable ignored) {
            }
            asBukkitCopyResolved = true;
            return asBukkitCopy;
        }
    }

    /** 给掉出来的刀打上 noBladeStand 标记，防止模组把刀又变成一个尸体。 */
    public static boolean markNoBladeStand(Entity droppedItem) {
        Object handle = getHandle(droppedItem);
        if (handle == null) {
            return false;
        }
        try {
            Method data = ENTITY_DATA_CACHE.get(handle.getClass());
            if (data == null) {
                data = handle.getClass().getMethod("getEntityData");
                ENTITY_DATA_CACHE.put(handle.getClass(), data);
            }
            Object nbt = data.invoke(handle);
            if (nbt == null) {
                return false;
            }
            Method setBool = SET_BOOL_CACHE.get(nbt.getClass());
            if (setBool == null) {
                setBool = findBooleanSetter(nbt.getClass());
                if (setBool == null) {
                    return false;
                }
                SET_BOOL_CACHE.put(nbt.getClass(), setBool);
            }
            setBool.invoke(nbt, "noBladeStand", true);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** NBTTagCompound.setBoolean：生产环境是 SRG 名 func_74757_a，开发环境是 setBoolean。 */
    private static Method findBooleanSetter(Class<?> nbtClass) {
        for (String name : new String[]{"func_74757_a", "setBoolean"}) {
            try {
                return nbtClass.getMethod(name, String.class, boolean.class);
            } catch (Throwable ignored) {
            }
        }
        for (Method m : nbtClass.getMethods()) {
            Class<?>[] params = m.getParameterTypes();
            if (params.length == 2 && params[0] == String.class && params[1] == boolean.class
                    && m.getReturnType() == void.class) {
                return m;
            }
        }
        return null;
    }

    private static String craftPackage() {
        String p = craftPackage;
        if (p != null) {
            return p;
        }
        String name = Bukkit.getServer().getClass().getName();
        int idx = name.lastIndexOf('.');
        p = idx > 0 ? name.substring(0, idx) : "org.bukkit.craftbukkit.v1_12_R1";
        craftPackage = p;
        return p;
    }
}
