package com.antik.DexPatcher.Translation;

import com.antik.DexPatcher.Translation.MethodT.MethodMaker;
import com.antik.DexPatcher.Translation.antik.PairipClass;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.jf.dexlib2.AccessFlags;
import org.jf.dexlib2.HiddenApiRestriction;
import org.jf.dexlib2.iface.Annotation;
import org.jf.dexlib2.iface.ClassDef;
import org.jf.dexlib2.iface.Field;
import org.jf.dexlib2.iface.Method;
import org.jf.dexlib2.immutable.ImmutableAnnotation;
import org.jf.dexlib2.immutable.ImmutableClassDef;
import org.jf.dexlib2.immutable.ImmutableField;
import org.jf.dexlib2.immutable.value.ImmutableBooleanEncodedValue;
import org.jf.dexlib2.immutable.value.ImmutableEncodedValue;

/* JADX INFO: loaded from: classes3.dex */
public class TranslationRewriter {
    private final TranslationData data;

    public TranslationRewriter(TranslationData data) {
        this.data = data;
    }

    public ClassDef rewrite(ClassDef cd) {
        String type = cd.getType();
        if (PairipClass.APPLICATION.type.equals(type)) {
            return patchApplication(cd);
        }
        if (PairipClass.STARTUP_LAUNCHER.type.equals(type)) {
            return patchStartupLauncher(cd);
        }
        if (PairipClass.VM_RUNNER.type.equals(type)) {
            return patchVMRunner(cd);
        }
        if (PairipClass.LICENSE_CLIENT_V3.type.equals(type)) {
            return patchLicenseClient(cd);
        }
        return cd;
    }

    private ClassDef patchApplication(ClassDef cd) {
        List<Method> methods = new ArrayList<>();
        for (Method m : cd.getMethods()) {
            if ("<init>".equals(m.getName())) {
                methods.add(MethodMaker.createCleanConstructor(m, cd.getSuperclass()));
            }
        }
        methods.add(MethodMaker.createClinit());
        return new ImmutableClassDef(cd.getType(), cd.getAccessFlags(), cd.getSuperclass(), cd.getInterfaces(), cd.getSourceFile(), cd.getAnnotations(), cd.getStaticFields(), cd.getInstanceFields(), methods, (Iterable<? extends Method>) null);
    }

    private ClassDef patchVMRunner(ClassDef cd) {
        List<Method> methods = new ArrayList<>();
        methods.add(MethodMaker.createPrivateConstructor(cd.getType(), cd.getSuperclass()));
        for (Method m : cd.getMethods()) {
            if ("invoke".equals(m.getName())) {
                methods.add(MethodMaker.createReturnNull(m));
            }
        }
        return new ImmutableClassDef(cd.getType(), AccessFlags.PUBLIC.getValue(), cd.getSuperclass(), cd.getInterfaces(), cd.getSourceFile(), (Collection<? extends Annotation>) null, (Iterable<? extends Field>) null, (Iterable<? extends Field>) null, methods, (Iterable<? extends Method>) null);
    }

    private ClassDef patchLicenseClient(ClassDef cd) {
        List<Method> methods = new ArrayList<>();
        for (Method m : cd.getMethods()) {
            if ("<init>".equals(m.getName())) {
                methods.add(MethodMaker.createCleanConstructor(m, cd.getSuperclass()));
            } else if ("onActivityCreate".equals(m.getName())) {
                methods.add(MethodMaker.createReturnVoid(m));
            }
        }
        return new ImmutableClassDef(cd.getType(), cd.getAccessFlags(), cd.getSuperclass(), cd.getInterfaces(), cd.getSourceFile(), cd.getAnnotations(), cd.getStaticFields(), cd.getInstanceFields(), methods, (Iterable<? extends Method>) null);
    }

    private ClassDef patchStartupLauncher(ClassDef cd) {
        List<Method> methods = new ArrayList<>();
        for (Method m : cd.getMethods()) {
            if ("<init>".equals(m.getName())) {
                methods.add(m);
            }
        }
        methods.add(MethodMaker.createLaunch(this.data.hasMethods));
        methods.add(MethodMaker.createRestoreString(this.data));
        methods.add(MethodMaker.createRestoreStringHelper());
        if (this.data.hasMethods) {
            methods.add(MethodMaker.createRestoreMethod(this.data));
        }
        List<ImmutableField> fields = new ArrayList<>();
        fields.add(new ImmutableField(cd.getType(), "launchCalled", "Z", AccessFlags.PRIVATE.getValue() | AccessFlags.STATIC.getValue(), (ImmutableEncodedValue) ImmutableBooleanEncodedValue.FALSE_VALUE, (java.util.Set<? extends org.jf.dexlib2.iface.Annotation>) null, (java.util.Set<org.jf.dexlib2.HiddenApiRestriction>) null));
        return new ImmutableClassDef(cd.getType(), cd.getAccessFlags(), cd.getSuperclass(), cd.getInterfaces(), cd.getSourceFile(), cd.getAnnotations(), fields, cd.getInstanceFields(), methods, (Iterable<? extends Method>) null);
    }
}
