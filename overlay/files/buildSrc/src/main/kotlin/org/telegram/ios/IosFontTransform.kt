package org.telegram.ios

import com.android.build.api.instrumentation.AsmClassVisitorFactory
import com.android.build.api.instrumentation.ClassContext
import com.android.build.api.instrumentation.ClassData
import com.android.build.api.instrumentation.InstrumentationParameters
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes

/**
 * iOS design-system port: pins SF Pro at build time, independent of the reflection in IosFonts.install()
 * (which hidden-API policy or an OEM framework may block).
 *
 * Rewrites the bytecode of the app module:
 *  - after `new android.graphics.Paint(...)` / `new android.text.TextPaint(...)` and after the super() call of a
 *    direct Paint/TextPaint subclass  ->  IosFonts.onNewPaint(paint)   (SF Pro Text if no typeface was set)
 *  - GETSTATIC Typeface.DEFAULT / SANS_SERIF / DEFAULT_BOLD / MONOSPACE  ->  IosFonts.typeface*()
 *  - Typeface.create(String, int) / create(Typeface, int) / create(Typeface, int, boolean) /
 *    defaultFromStyle(int)  ->  IosFonts equivalents (sans-serif*, monospace and null map to SF; serif, condensed
 *    and custom fonts pass through untouched)
 *  - Paint.setTypeface(null)  ->  SF Pro Text (IosFonts.paintSetTypeface)
 * org.telegram.ui.ios.* is excluded (IosFonts itself needs the real platform values).
 */
abstract class IosFontClassVisitorFactory : AsmClassVisitorFactory<InstrumentationParameters.None> {

    override fun createClassVisitor(classContext: ClassContext, nextClassVisitor: ClassVisitor): ClassVisitor {
        return IosFontClassVisitor(classContext.currentClassData.superClasses.firstOrNull(), nextClassVisitor) { owner ->
            isTextViewClass(classContext, owner)
        }
    }

    override fun isInstrumentable(classData: ClassData): Boolean {
        val n = classData.className
        return !n.startsWith("org.telegram.ui.ios.")
    }
}

private val textViewCache = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

/** owner (internal name) is android.widget.TextView or its subclass (EditText, Button, app classes...). */
private fun isTextViewClass(classContext: ClassContext, owner: String): Boolean {
    if (owner == TEXT_VIEW) return true
    if (owner.startsWith("[")) return false
    return textViewCache.getOrPut(owner) {
        try {
            val data = classContext.loadClassData(owner.replace('/', '.'))
            data != null && data.superClasses.contains("android.widget.TextView")
        } catch (e: Throwable) {
            false
        }
    }
}

private const val TEXT_VIEW = "android/widget/TextView"
private const val IOS_FONTS = "org/telegram/ui/ios/IosFonts"
private const val TYPEFACE = "android/graphics/Typeface"
private const val PAINT = "android/graphics/Paint"
private const val TEXT_PAINT = "android/text/TextPaint"
private const val TF_DESC = "Landroid/graphics/Typeface;"

private class IosFontClassVisitor(superClassName: String?, cv: ClassVisitor, private val isTextView: (String) -> Boolean) : ClassVisitor(Opcodes.ASM9, cv) {

    private var superName: String? = superClassName?.replace('.', '/')

    override fun visit(version: Int, access: Int, name: String?, signature: String?, superName: String?, interfaces: Array<out String>?) {
        this.superName = superName
        super.visit(version, access, name, signature, superName, interfaces)
    }

    override fun visitMethod(access: Int, name: String, descriptor: String, signature: String?, exceptions: Array<out String>?): MethodVisitor {
        val mv = super.visitMethod(access, name, descriptor, signature, exceptions)
        val isPaintSubclassCtor = name == "<init>" && (superName == PAINT || superName == TEXT_PAINT)
        return IosFontMethodVisitor(mv, isPaintSubclassCtor, superName, isTextView)
    }
}

private class IosFontMethodVisitor(
    mv: MethodVisitor,
    private val paintSubclassCtor: Boolean,
    private val superName: String?,
    private val isTextView: (String) -> Boolean
) : MethodVisitor(Opcodes.ASM9, mv) {

    /** Types of `NEW` instructions whose constructor has not been called yet. */
    private val pendingNew = ArrayList<String>()
    private var extraStack = 0
    private var superCtorHooked = false

    override fun visitTypeInsn(opcode: Int, type: String) {
        if (opcode == Opcodes.NEW) {
            pendingNew.add(type)
        }
        super.visitTypeInsn(opcode, type)
    }

    override fun visitFieldInsn(opcode: Int, owner: String, name: String, descriptor: String) {
        if (opcode == Opcodes.GETSTATIC && owner == TYPEFACE && descriptor == TF_DESC) {
            val getter = when (name) {
                "DEFAULT" -> "typefaceDefault"
                "SANS_SERIF" -> "typefaceSansSerif"
                "DEFAULT_BOLD" -> "typefaceDefaultBold"
                "MONOSPACE" -> "typefaceMonospace"
                else -> null
            }
            if (getter != null) {
                super.visitMethodInsn(Opcodes.INVOKESTATIC, IOS_FONTS, getter, "()$TF_DESC", false)
                return
            }
        }
        super.visitFieldInsn(opcode, owner, name, descriptor)
    }

    override fun visitMethodInsn(opcode: Int, owner: String, name: String, descriptor: String, isInterface: Boolean) {
        if (opcode == Opcodes.INVOKESTATIC && owner == TYPEFACE) {
            val replacement = when {
                name == "create" && descriptor == "(Ljava/lang/String;I)$TF_DESC" -> "createFromName"
                name == "create" && descriptor == "(${TF_DESC}I)$TF_DESC" -> "createFromFamily"
                name == "create" && descriptor == "(${TF_DESC}IZ)$TF_DESC" -> "createFromFamilyWeight"
                name == "defaultFromStyle" && descriptor == "(I)$TF_DESC" -> "defaultFromStyle"
                else -> null
            }
            if (replacement != null) {
                super.visitMethodInsn(Opcodes.INVOKESTATIC, IOS_FONTS, replacement, descriptor, false)
                return
            }
        }
        if (opcode == Opcodes.INVOKEVIRTUAL && (owner == PAINT || owner == TEXT_PAINT)
            && name == "setTypeface" && descriptor == "($TF_DESC)$TF_DESC") {
            super.visitMethodInsn(Opcodes.INVOKESTATIC, IOS_FONTS, "paintSetTypeface", "(L$PAINT;$TF_DESC)$TF_DESC", false)
            return
        }

        // Stage 14: авто-трекинг SF (Paint/TextPaint.setTextSize, TextView.setTextSize/setTypeface)
        if (opcode == Opcodes.INVOKEVIRTUAL && (owner == PAINT || owner == TEXT_PAINT)
            && name == "setTextSize" && descriptor == "(F)V") {
            super.visitMethodInsn(Opcodes.INVOKESTATIC, IOS_FONTS, "paintSetTextSize", "(L$PAINT;F)V", false)
            return
        }
        if (opcode == Opcodes.INVOKEVIRTUAL && (name == "setTextSize" || name == "setTypeface")
            && (descriptor == "(IF)V" || descriptor == "(F)V" || descriptor == "($TF_DESC)V")
            && !(name == "setTextSize" && descriptor == "($TF_DESC)V") && !(name == "setTypeface" && descriptor != "($TF_DESC)V")
            && isTextView(owner)) {
            val target = if (name == "setTextSize") "textViewSetTextSize" else "textViewSetTypeface"
            val args = descriptor.substring(1, descriptor.indexOf(')'))
            super.visitMethodInsn(Opcodes.INVOKESTATIC, IOS_FONTS, target, "(L$TEXT_VIEW;$args)V", false)
            return
        }

        super.visitMethodInsn(opcode, owner, name, descriptor, isInterface)

        if (opcode == Opcodes.INVOKESPECIAL && name == "<init>") {
            if (pendingNew.isNotEmpty() && pendingNew[pendingNew.size - 1] == owner) {
                pendingNew.removeAt(pendingNew.size - 1)
                if (owner == PAINT || owner == TEXT_PAINT) {
                    // stack: ..., paint  ->  ..., paint, paint  ->  ..., paint
                    super.visitInsn(Opcodes.DUP)
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, IOS_FONTS, "onNewPaint", "(L$PAINT;)V", false)
                    extraStack = maxOf(extraStack, 1)
                }
            } else if (paintSubclassCtor && !superCtorHooked && owner == superName) {
                // super(...) of a direct Paint/TextPaint subclass (e.g. an anonymous `new TextPaint() {...}`)
                superCtorHooked = true
                super.visitVarInsn(Opcodes.ALOAD, 0)
                super.visitMethodInsn(Opcodes.INVOKESTATIC, IOS_FONTS, "onNewPaint", "(L$PAINT;)V", false)
                extraStack = maxOf(extraStack, 1)
            }
        }
    }

    override fun visitMaxs(maxStack: Int, maxLocals: Int) {
        super.visitMaxs(maxStack + extraStack, maxLocals)
    }
}
