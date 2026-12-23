package klite.json

import ch.tutteli.atrium.api.fluent.en_GB.toEqual
import ch.tutteli.atrium.api.verbs.expect
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import kotlin.reflect.KClass

class TSGeneratorTest {
  val out = ByteArrayOutputStream()
  val ts = TSGenerator(out = PrintStream(out))

  @Test fun enum() {
    expect(ts.render(SomeEnum::class)).toEqual(/* language=TypeScript */ "enum SomeEnum {HELLO = 'HELLO', WORLD = 'WORLD'}")
    expect(ts.render(SomeData.Status::class)).toEqual(/* language=TypeScript */ "enum SomeDataStatus {ACTIVE = 'ACTIVE'}")
  }

  @Test fun `enum with fields`() {
    expect(ts.render(EnumWithFields::class)).toEqual(/* language=TypeScript */ """
      enum EnumWithFields {HELLO = 'HELLO', WORLD = 'WORLD'}
      export const EnumWithFieldsData = {HELLO: {bool: true, num: 1, other: SomeEnum.HELLO}, WORLD: {bool: false, num: 2, other: SomeEnum.WORLD}}
    """.trimIndent())
  }

  @Test fun `enum with fields prints referenced enums before it`() {
    val generator = object: TSGenerator(out = PrintStream(out)) {
      fun print(cls: KClass<*>) = printClass(cls)
    }
    generator.print(EnumWithFields::class)
    expect(out.toString()).toEqual(/* language=TypeScript */ """
      // class klite.json.SomeEnum
      export enum SomeEnum {HELLO = 'HELLO', WORLD = 'WORLD'}
      // class klite.json.EnumWithFields
      export enum EnumWithFields {HELLO = 'HELLO', WORLD = 'WORLD'}
      export const EnumWithFieldsData = {HELLO: {bool: true, num: 1, other: SomeEnum.HELLO}, WORLD: {bool: false, num: 2, other: SomeEnum.WORLD}}
    """.trimIndent() + "\n")
  }

  @Test fun `prints each class only once`() {
    val generator = object: TSGenerator(out = PrintStream(out)) {
      fun print(cls: KClass<*>) = printClass(cls)
    }
    generator.print(EnumWithFields::class)
    generator.print(SomeEnum::class)
    generator.print(EnumWithFields::class)
    expect(out.toString()).toEqual(/* language=TypeScript */ """
      // class klite.json.SomeEnum
      export enum SomeEnum {HELLO = 'HELLO', WORLD = 'WORLD'}
      // class klite.json.EnumWithFields
      export enum EnumWithFields {HELLO = 'HELLO', WORLD = 'WORLD'}
      export const EnumWithFieldsData = {HELLO: {bool: true, num: 1, other: SomeEnum.HELLO}, WORLD: {bool: false, num: 2, other: SomeEnum.WORLD}}
    """.trimIndent() + "\n")
  }

  @Test fun inline() {
    expect(ts.render(MyId::class)).toEqual(/* language=TypeScript */ "type MyId<T> = string")
    expect(ts.render(CountryCode::class)).toEqual(/* language=TypeScript */ "type CountryCode = string")
  }

  @Test fun `full value classes`() {
    expect(ts.render(Point::class)).toEqual(/* language=TypeScript */ "interface Point {x: number; y: number}")
    expect(ts.render(Label::class)).toEqual(/* language=TypeScript */ "interface Label {text: string}")
    expect(ts.render(Interval::class)).toEqual(/* language=TypeScript */ """
      export type Interval = IntervalDays
      export interface IntervalDays {start: number; end: number}
    """.trimIndent())
  }

  @Test fun `custom types with type parameter`() {
    expect(ts.render(CustomTypes::class)).toEqual(/* language=TypeScript */ "interface CustomTypes {id: TSID<CustomTypes>; date: LocalDate}")
    ts.printCustomTypes()
    expect(out.toString()).toEqual(/* language=TypeScript */ $$"""

      // klite.TSID
      export type TSID<T> = string & {_of?: T}
      // java.time.LocalDate
      export type LocalDate = `${number}-${number}-${number}`
    """.trimIndent() + "\n")
  }

  @Test fun `interface`() {
    expect(ts.render(NoProps::class)).toEqual(null)

    expect(ts.render(Person::class)).toEqual( // language=TypeScript
      "interface Person {name: string; hello: SomeEnum}")

    expect(ts.render(SomeData::class)).toEqual( // language=TypeScript
      "interface SomeData {name: string; age: number; birthDate?: LocalDate; id: MyId<SomeData>; other?: SomeData; " +
        "list: Array<SomeData>; map: Partial<Record<SomeEnum, Array<SomeData>>>; any: any; status: SomeDataStatus; " +
        "field: keyof Person; bytes: Array<number>; tsid: TSID<SomeData>; hello: SomeEnum}")

    expect(ts.render(FieldRule::class)).toEqual( // language=TypeScript
      "interface FieldRule<T> {field: keyof Hello; limits: Record<any, number>}")
  }

  @Test fun `sealed classes`() {
    expect(ts.render(Shape::class)).toEqual(/* language=TypeScript */ """
      export type Shape = ShapeCircle | ShapeRect
      export interface ShapeCircle {radius: number}
      export interface ShapeRect {width: number; height: number}
    """.trimIndent())
  }

  @Test fun `printTestData with ByteArray`() {
    ts.printTestData(ByteArrayTestData::class as KClass<Any>)
    expect(out.toString()).toEqual(/* language=TypeScript */ """

      // klite.json.ByteArrayTestData
      export const bytes = [1,2,3] as Array<number>
      export const name = "test" as string
    """.trimIndent() + "\n")
  }
}
