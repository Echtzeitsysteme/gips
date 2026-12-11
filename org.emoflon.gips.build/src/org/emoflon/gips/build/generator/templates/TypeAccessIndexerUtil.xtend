package org.emoflon.gips.build.generator.templates

import java.util.LinkedList
import java.util.List
import org.eclipse.emf.ecore.EClass
import org.eclipse.emf.ecore.EObject
import org.eclipse.emf.ecore.EReference
import org.emoflon.gips.intermediate.GipsIntermediate.AttributeExpression
import org.emoflon.gips.intermediate.GipsIntermediate.BooleanBinaryExpression
import org.emoflon.gips.intermediate.GipsIntermediate.BooleanBinaryOperator
import org.emoflon.gips.intermediate.GipsIntermediate.BooleanUnaryExpression
import org.emoflon.gips.intermediate.GipsIntermediate.BooleanUnaryOperator
import org.emoflon.gips.intermediate.GipsIntermediate.ContextReference
import org.emoflon.gips.intermediate.GipsIntermediate.GipsIntermediatePackage
import org.emoflon.gips.intermediate.GipsIntermediate.MemberReference
import org.emoflon.gips.intermediate.GipsIntermediate.NodeExpression
import org.emoflon.gips.intermediate.GipsIntermediate.RelationalExpression
import org.emoflon.gips.intermediate.GipsIntermediate.RelationalOperator
import org.emoflon.gips.intermediate.GipsIntermediate.SetFilter
import org.emoflon.gips.intermediate.GipsIntermediate.SetOperation

class TypeAccessIndexerUtil {

	/**
	 * One indexable conjunct `element.<path> == <contextSide>`.
	 */
	@org.eclipse.xtend.lib.annotations.Data
	static class IndexableAccess {
		String path
		ContextReference contextSide
	}

	/**
	 * Walks the leading chain of filter operations (joins are transformed into filters) and returns
	 * all conjuncts `element.r1.r2...rn == <context object>` where every `ri` is a single-valued
	 * EReference. Everything else (e.g., paths ending in attributes) is left to the trailing filter.
	 *
	 * @param contextIsEObject true if a plain `context` is a model object (type constraints/functions)
	 */
	static def List<IndexableAccess> findIndexableAccesses(SetOperation operation, EClass type,
		boolean contextIsEObject) {
		val results = new LinkedList<IndexableAccess>
		var current = operation
		while(current instanceof SetFilter) {
			val filter = current as SetFilter
			collect(filter.expression, type, contextIsEObject, results)
			current = filter.next
		}
		return results
	}

	private static def void collect(EObject expr, EClass type, boolean contextIsEObject,
		List<IndexableAccess> results) {
		if(expr instanceof BooleanBinaryExpression) {
			if(expr.operator == BooleanBinaryOperator.AND) {
				collect(expr.lhs, type, contextIsEObject, results)
				collect(expr.rhs, type, contextIsEObject, results)
			}
		} else if(expr instanceof BooleanUnaryExpression) {
			if(expr.operator == BooleanUnaryOperator.BRACKET)
				collect(expr.operand, type, contextIsEObject, results)
		} else if(expr instanceof RelationalExpression) {
			if(expr.operator == RelationalOperator.EQUAL) {
				val lhsPath = getElementReferencePath(expr.lhs, type)
				val rhsPath = getElementReferencePath(expr.rhs, type)
				if(lhsPath !== null && isContextObjectAccess(expr.rhs, contextIsEObject))
					results.add(new IndexableAccess(lhsPath, expr.rhs as ContextReference))
				else if(rhsPath !== null && isContextObjectAccess(expr.lhs, contextIsEObject))
					results.add(new IndexableAccess(rhsPath, expr.lhs as ContextReference))
			}
		}
	}

	/**
	 * Returns e.g. "shift.room" for `element.shift.room` if every step is a single-valued EReference
	 * that is defined for the (static) type at that position. Returns null otherwise.
	 */
	private static def String getElementReferencePath(EObject obj, EClass type) {
		if(!(obj instanceof MemberReference))
			return null
		val ref = obj as MemberReference
		if(ref.local || ref.setExpression !== null)
			return null

		val names = new LinkedList<String>
		var EClass currentType = type
		var member = ref.member
		while(member !== null) {
			if(!(member instanceof AttributeExpression))
				return null
			val feature = (member as AttributeExpression).feature
			// attribute or multi-valued step -> leave the whole conjunct to the trailing filter
			if(!(feature instanceof EReference) || feature.many || !currentType.EAllReferences.contains(feature))
				return null
			names.add(feature.name)
			currentType = (feature as EReference).EReferenceType
			member = member.next
		}
		return if(names.empty) null else names.join(".")
	}

	/**
	 * A local expression evaluating to exactly one EObject:
	 * `context`, `context.nodes.x`, `context.ref`, `context.nodes.x.ref`, ...
	 */
	private static def boolean isContextObjectAccess(EObject obj, boolean contextIsEObject) {
		if(!(obj instanceof ContextReference))
			return false
		val ref = obj as ContextReference
		if(!ref.local || ref.setExpression !== null)
			return false

		if(ref.eClass === GipsIntermediatePackage.Literals.CONTEXT_REFERENCE)
			return contextIsEObject

		if(!(ref instanceof MemberReference))
			return false

		var member = (ref as MemberReference).member
		while(member !== null) {
			if(member instanceof AttributeExpression) {
				val feature = (member as AttributeExpression).feature
				if(!(feature instanceof EReference) || feature.many)
					return false
			} else if(!(member instanceof NodeExpression)) {
				return false
			}
			member = member.next
		}
		return true
	}
}