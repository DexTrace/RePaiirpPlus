package com.antik.DexPatcher.Translation.MethodT;

import com.antik.DexPatcher.Translation.TranslationData;
import com.antik.DexPatcher.Translation.antik.PairipClass;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import org.jf.dexlib2.AccessFlags;
import org.jf.dexlib2.HiddenApiRestriction;
import org.jf.dexlib2.Opcode;
import org.jf.dexlib2.builder.Label;
import org.jf.dexlib2.builder.MethodImplementationBuilder;
import org.jf.dexlib2.builder.instruction.BuilderInstruction10x;
import org.jf.dexlib2.builder.instruction.BuilderInstruction11n;
import org.jf.dexlib2.builder.instruction.BuilderInstruction11x;
import org.jf.dexlib2.builder.instruction.BuilderInstruction21c;
import org.jf.dexlib2.builder.instruction.BuilderInstruction21t;
import org.jf.dexlib2.builder.instruction.BuilderInstruction35c;
import org.jf.dexlib2.iface.Annotation;
import org.jf.dexlib2.iface.Method;
import org.jf.dexlib2.iface.MethodParameter;
import org.jf.dexlib2.immutable.ImmutableMethod;
import org.jf.dexlib2.immutable.ImmutableMethodParameter;
import org.jf.dexlib2.immutable.reference.ImmutableFieldReference;
import org.jf.dexlib2.immutable.reference.ImmutableMethodReference;
import org.jf.dexlib2.immutable.reference.ImmutableStringReference;
import org.jf.dexlib2.immutable.reference.ImmutableTypeReference;

/* JADX INFO: loaded from: classes3.dex */
public class MethodMaker {
    public static ImmutableMethod createCleanConstructor(Method method, String superclass) {
        MethodImplementationBuilder builder = new MethodImplementationBuilder(method.getParameters().size() + 1);
        builder.addInstruction(new BuilderInstruction35c(Opcode.INVOKE_DIRECT, 1, 0, 0, 0, 0, 0, new ImmutableMethodReference(superclass, "<init>", Collections.<String>emptyList(), "V")));
        builder.addInstruction(new BuilderInstruction10x(Opcode.RETURN_VOID));
        return new ImmutableMethod(method.getDefiningClass(), method.getName(), method.getParameters(), method.getReturnType(), method.getAccessFlags(), method.getAnnotations(), method.getHiddenApiRestrictions(), builder.getMethodImplementation());
    }

    public static ImmutableMethod createPrivateConstructor(String className, String superclass) {
        MethodImplementationBuilder builder = new MethodImplementationBuilder(1);
        builder.addInstruction(new BuilderInstruction35c(Opcode.INVOKE_DIRECT, 1, 0, 0, 0, 0, 0, new ImmutableMethodReference(superclass, "<init>", Collections.<String>emptyList(), "V")));
        builder.addInstruction(new BuilderInstruction10x(Opcode.RETURN_VOID));
        return new ImmutableMethod(className, "<init>", (Iterable<? extends MethodParameter>) null, "V", AccessFlags.PRIVATE.getValue() | AccessFlags.CONSTRUCTOR.getValue(), (Set<? extends Annotation>) null, (Set<HiddenApiRestriction>) null, builder.getMethodImplementation());
    }

    public static ImmutableMethod createReturnNull(Method method) {
        MethodImplementationBuilder builder = new MethodImplementationBuilder(2);
        builder.addInstruction(new BuilderInstruction11n(Opcode.CONST_4, 0, 0));
        builder.addInstruction(new BuilderInstruction11x(Opcode.RETURN_OBJECT, 0));
        return new ImmutableMethod(method.getDefiningClass(), method.getName(), method.getParameters(), method.getReturnType(), method.getAccessFlags(), method.getAnnotations(), method.getHiddenApiRestrictions(), builder.getMethodImplementation());
    }

    public static ImmutableMethod createReturnVoid(Method method) {
        MethodImplementationBuilder builder = new MethodImplementationBuilder(2);
        builder.addInstruction(new BuilderInstruction10x(Opcode.RETURN_VOID));
        return new ImmutableMethod(method.getDefiningClass(), method.getName(), method.getParameters(), method.getReturnType(), method.getAccessFlags(), method.getAnnotations(), method.getHiddenApiRestrictions(), builder.getMethodImplementation());
    }

    public static ImmutableMethod createLaunch(boolean hasMethods) {
        MethodImplementationBuilder builder = new MethodImplementationBuilder(3);
        String startupLauncher = PairipClass.STARTUP_LAUNCHER.type;
        builder.addInstruction(new BuilderInstruction21c(Opcode.CONST_CLASS, 0, new ImmutableTypeReference(startupLauncher)));
        builder.addInstruction(new BuilderInstruction11x(Opcode.MONITOR_ENTER, 0));
        Label tryStart = builder.addLabel("try_start");
        builder.addInstruction(new BuilderInstruction21c(Opcode.SGET_BOOLEAN, 1, new ImmutableFieldReference(startupLauncher, "launchCalled", "Z")));
        Label tryEnd = builder.addLabel("try_end");
        builder.addInstruction(new BuilderInstruction21t(Opcode.IF_EQZ, 1, builder.getLabel("cond_false")));
        builder.addInstruction(new BuilderInstruction11x(Opcode.MONITOR_EXIT, 0));
        builder.addInstruction(new BuilderInstruction10x(Opcode.RETURN_VOID));
        builder.addLabel("cond_false");
        builder.addInstruction(new BuilderInstruction11n(Opcode.CONST_4, 1, 1));
        Label tryStart2 = builder.addLabel("try_start_2");
        builder.addInstruction(new BuilderInstruction21c(Opcode.SPUT_BOOLEAN, 1, new ImmutableFieldReference(startupLauncher, "launchCalled", "Z")));
        builder.addInstruction(new BuilderInstruction35c(Opcode.INVOKE_STATIC, 0, 0, 0, 0, 0, 0, new ImmutableMethodReference(startupLauncher, "restoreString", Collections.<String>emptyList(), "V")));
        if (hasMethods) {
            builder.addInstruction(new BuilderInstruction35c(Opcode.INVOKE_STATIC, 0, 0, 0, 0, 0, 0, new ImmutableMethodReference(startupLauncher, "restoreMethod", Collections.<String>emptyList(), "V")));
        }
        Label tryEnd2 = builder.addLabel("try_end_2");
        builder.addInstruction(new BuilderInstruction11x(Opcode.MONITOR_EXIT, 0));
        builder.addInstruction(new BuilderInstruction10x(Opcode.RETURN_VOID));
        Label catchAll = builder.addLabel("catchall");
        builder.addInstruction(new BuilderInstruction11x(Opcode.MOVE_EXCEPTION, 1));
        Label tryStart3 = builder.addLabel("try_start_3");
        builder.addInstruction(new BuilderInstruction11x(Opcode.MONITOR_EXIT, 0));
        Label tryEnd3 = builder.addLabel("try_end_3");
        builder.addInstruction(new BuilderInstruction11x(Opcode.THROW, 1));
        builder.addCatch(tryStart, tryEnd, catchAll);
        builder.addCatch(tryStart2, tryEnd2, catchAll);
        builder.addCatch(tryStart3, tryEnd3, catchAll);
        return new ImmutableMethod(startupLauncher, "launch", (Iterable<? extends MethodParameter>) null, "V", AccessFlags.STATIC.getValue() | AccessFlags.PUBLIC.getValue() | AccessFlags.DECLARED_SYNCHRONIZED.getValue(), (Set<? extends Annotation>) null, (Set<HiddenApiRestriction>) null, builder.getMethodImplementation());
    }

    public static ImmutableMethod createRestoreString(TranslationData data) {
        MethodImplementationBuilder builder = new MethodImplementationBuilder(3);
        String startupLauncher = PairipClass.STARTUP_LAUNCHER.type;
        for (Map.Entry<String, TranslationData.Entry> entry : data.entries.entrySet()) {
            if ("java.lang.String".equals(entry.getValue().type)) {
                String targetClass = TranslationData.normalizeClassName(entry.getKey());
                String className = targetClass;
                if (className.startsWith("L") && className.endsWith(";")) {
                    className = className.substring(1, className.length() - 1).replace('/', '.');
                }
                for (Map.Entry<String, String> field : entry.getValue().fields.entrySet()) {
                    builder.addInstruction(new BuilderInstruction21c(Opcode.CONST_STRING, 0, new ImmutableStringReference(className)));
                    builder.addInstruction(new BuilderInstruction21c(Opcode.CONST_STRING, 1, new ImmutableStringReference(field.getKey())));
                    builder.addInstruction(new BuilderInstruction21c(Opcode.CONST_STRING, 2, new ImmutableStringReference(field.getValue())));
                    builder.addInstruction(new BuilderInstruction35c(Opcode.INVOKE_STATIC, 3, 0, 1, 2, 0, 0,
                            new ImmutableMethodReference(startupLauncher, "rss", Arrays.asList("Ljava/lang/String;", "Ljava/lang/String;", "Ljava/lang/String;"), "V")));
                }
            }
        }
        builder.addInstruction(new BuilderInstruction10x(Opcode.RETURN_VOID));
        return new ImmutableMethod(startupLauncher, "restoreString", (Iterable<? extends MethodParameter>) null, "V", AccessFlags.STATIC.getValue() | AccessFlags.PRIVATE.getValue(), (Set<? extends Annotation>) null, (Set<HiddenApiRestriction>) null, builder.getMethodImplementation());
    }

    /** Helper: reflection-based static String field restore with internal try-catch (fast/safe codegen). */
    public static ImmutableMethod createRestoreStringHelper() {
        MethodImplementationBuilder builder = new MethodImplementationBuilder(4);
        String startupLauncher = PairipClass.STARTUP_LAUNCHER.type;
        Label tryStart = builder.addLabel("rss_ts");
        // Class<?> c = Class.forName(p0);
        builder.addInstruction(new BuilderInstruction35c(Opcode.INVOKE_STATIC, 1, 1, 0, 0, 0, 0,
                new ImmutableMethodReference("Ljava/lang/Class;", "forName", Collections.singletonList("Ljava/lang/String;"), "Ljava/lang/Class;")));
        builder.addInstruction(new BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, 0));
        // Field f = c.getDeclaredField(p1);
        builder.addInstruction(new BuilderInstruction35c(Opcode.INVOKE_VIRTUAL, 2, 0, 2, 0, 0, 0,
                new ImmutableMethodReference("Ljava/lang/Class;", "getDeclaredField", Collections.singletonList("Ljava/lang/String;"), "Ljava/lang/reflect/Field;")));
        builder.addInstruction(new BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, 0));
        // f.setAccessible(true);
        builder.addInstruction(new BuilderInstruction11n(Opcode.CONST_4, 1, 1));
        builder.addInstruction(new BuilderInstruction35c(Opcode.INVOKE_VIRTUAL, 2, 0, 1, 0, 0, 0,
                new ImmutableMethodReference("Ljava/lang/reflect/Field;", "setAccessible", Collections.singletonList("Z"), "V")));
        // f.set(null, p2);
        builder.addInstruction(new BuilderInstruction11n(Opcode.CONST_4, 1, 0));
        builder.addInstruction(new BuilderInstruction35c(Opcode.INVOKE_VIRTUAL, 3, 0, 1, 3, 0, 0,
                new ImmutableMethodReference("Ljava/lang/reflect/Field;", "set", Arrays.asList("Ljava/lang/Object;", "Ljava/lang/Object;"), "V")));
        Label cont = builder.getLabel("rss_c");
        builder.addInstruction(new org.jf.dexlib2.builder.instruction.BuilderInstruction10t(Opcode.GOTO, cont));
        Label tryEnd = builder.addLabel("rss_te");
        Label handler = builder.addLabel("rss_h");
        builder.addInstruction(new BuilderInstruction11x(Opcode.MOVE_EXCEPTION, 0));
        builder.addLabel("rss_c");
        builder.addInstruction(new BuilderInstruction10x(Opcode.RETURN_VOID));
        builder.addCatch(tryStart, tryEnd, handler);
        return new ImmutableMethod(startupLauncher, "rss", Arrays.asList(
                new org.jf.dexlib2.immutable.ImmutableMethodParameter("Ljava/lang/String;", (java.util.Set<? extends Annotation>) null, (String) null),
                new org.jf.dexlib2.immutable.ImmutableMethodParameter("Ljava/lang/String;", (java.util.Set<? extends Annotation>) null, (String) null),
                new org.jf.dexlib2.immutable.ImmutableMethodParameter("Ljava/lang/String;", (java.util.Set<? extends Annotation>) null, (String) null)
        ), "V", AccessFlags.STATIC.getValue() | AccessFlags.PRIVATE.getValue(), (java.util.Set<? extends Annotation>) null, (java.util.Set<HiddenApiRestriction>) null, builder.getMethodImplementation());
    }

    public static ImmutableMethod createRestoreMethod(TranslationData data) {
        MethodImplementationBuilder builder = new MethodImplementationBuilder(1);
        String startupLauncher = PairipClass.STARTUP_LAUNCHER.type;
        for (Map.Entry<String, TranslationData.Entry> entry : data.entries.entrySet()) {
            if ("java.lang.reflect.Method".equals(entry.getValue().type)) {
                String targetClass = TranslationData.normalizeClassName(entry.getKey());
                for (Map.Entry<String, String> field : entry.getValue().fields.entrySet()) {
                    builder.addInstruction(new BuilderInstruction21c(Opcode.CONST_STRING, 0, new ImmutableStringReference(field.getValue())));
                    builder.addInstruction(new BuilderInstruction35c(Opcode.INVOKE_STATIC, 1, 0, 0, 0, 0, 0, new ImmutableMethodReference("Lcom/pairip/RestoreMethod;", "get", Collections.singletonList("Ljava/lang/String;"), "Ljava/lang/reflect/Method;")));
                    builder.addInstruction(new BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, 0));
                    builder.addInstruction(new BuilderInstruction21c(Opcode.SPUT_OBJECT, 0, new ImmutableFieldReference(targetClass, field.getKey(), "Ljava/lang/reflect/Method;")));
                }
            }
        }
        builder.addInstruction(new BuilderInstruction10x(Opcode.RETURN_VOID));
        return new ImmutableMethod(startupLauncher, "restoreMethod", (Iterable<? extends MethodParameter>) null, "V", AccessFlags.STATIC.getValue() | AccessFlags.PRIVATE.getValue(), (Set<? extends Annotation>) null, (Set<HiddenApiRestriction>) null, builder.getMethodImplementation());
    }

    public static ImmutableMethod createClinit() {
        MethodImplementationBuilder builder = new MethodImplementationBuilder(1);
        builder.addInstruction(new BuilderInstruction21c(Opcode.CONST_STRING, 0, new ImmutableStringReference("RePairip 1.6.20")));
        builder.addInstruction(new BuilderInstruction35c(Opcode.INVOKE_STATIC, 0, 0, 0, 0, 0, 0, new ImmutableMethodReference(PairipClass.STARTUP_LAUNCHER.type, "launch", Collections.<String>emptyList(), "V")));
        builder.addInstruction(new BuilderInstruction10x(Opcode.RETURN_VOID));
        return new ImmutableMethod(PairipClass.APPLICATION.type, "<clinit>", (Iterable<? extends MethodParameter>) null, "V", AccessFlags.STATIC.getValue() | AccessFlags.CONSTRUCTOR.getValue(), (Set<? extends Annotation>) null, (Set<HiddenApiRestriction>) null, builder.getMethodImplementation());
    }
}
