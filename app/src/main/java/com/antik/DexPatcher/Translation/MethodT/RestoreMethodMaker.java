package com.antik.DexPatcher.Translation.MethodT;

import com.google.common.collect.ImmutableSet;
import java.util.Collection;
import java.util.Collections;
import java.util.Set;
import org.jf.dexlib2.AccessFlags;
import org.jf.dexlib2.HiddenApiRestriction;
import org.jf.dexlib2.Opcode;
import org.jf.dexlib2.builder.MethodImplementationBuilder;
import org.jf.dexlib2.builder.instruction.BuilderInstruction11n;
import org.jf.dexlib2.builder.instruction.BuilderInstruction11x;
import org.jf.dexlib2.iface.Annotation;
import org.jf.dexlib2.iface.Field;
import org.jf.dexlib2.iface.Method;
import org.jf.dexlib2.immutable.ImmutableAnnotation;
import org.jf.dexlib2.immutable.ImmutableClassDef;
import org.jf.dexlib2.immutable.ImmutableMethod;
import org.jf.dexlib2.immutable.ImmutableMethodParameter;

/* JADX INFO: loaded from: classes3.dex */
public class RestoreMethodMaker {
    public static ImmutableClassDef createRestoreMethodClass() {
        MethodImplementationBuilder builder = new MethodImplementationBuilder(3);
        builder.addInstruction(new BuilderInstruction11n(Opcode.CONST_4, 0, 0));
        builder.addInstruction(new BuilderInstruction11x(Opcode.RETURN_OBJECT, 0));
        ImmutableMethod getMethod = new ImmutableMethod("Lcom/pairip/RestoreMethod;", "get", Collections.singletonList(new ImmutableMethodParameter("Ljava/lang/String;", (ImmutableSet<? extends ImmutableAnnotation>) null, (String) null)), "Ljava/lang/reflect/Method;", AccessFlags.PUBLIC.getValue() | AccessFlags.STATIC.getValue(), (Set<? extends Annotation>) null, (Set<HiddenApiRestriction>) null, builder.getMethodImplementation());
        return new ImmutableClassDef("Lcom/pairip/RestoreMethod;", AccessFlags.PUBLIC.getValue(), "Ljava/lang/Object;", (Collection<String>) null, (String) null, (Collection<? extends Annotation>) null, (Iterable<? extends Field>) null, (Iterable<? extends Field>) null, Collections.singletonList(getMethod), (Iterable<? extends Method>) null);
    }
}
