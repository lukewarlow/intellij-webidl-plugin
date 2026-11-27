# Representative WebIDL examples

These original, synthetic fixtures follow patterns used by DOM, HTML, Fetch, URL,
File API, and HTML structured cloning. They are editor examples, not copies of
specification IDL or a claim of complete semantic conformance. The numbered files
form one self-contained set and exercise references between files.

Useful starting points:

- `03-dom.webidl`: inheritance, nullable types, named operations and arguments.
- `05-fetch.webidl`: typedef chains, promises, callbacks, records and mixins.
- `08-dictionaries-and-callbacks.webidl`: required, optional and inherited members.
- `09-partials-and-mixins.webidl`: navigation between definitions across files.
- `11-name-collisions.webidl`: types, operations, constants, arguments and dictionary
  members deliberately share names. Renaming a type must preserve member names.
  The constant/operation name collision deliberately triggers duplicate-member errors.
- `12-documentation-and-forwarding.webidl`: declaration comments, typedefs, partials,
  and `PutForwards` member navigation/completion.
- `01-globals.webidl`: `Worker` matches two globals; `Window` matches one.
- `02-events.webidl`: `Exposed=*` offers all global interfaces.
- `04-html.webidl`: WebIDL and HTML extended-attribute specification links.
- `06-collections.idl`: both file extensions, iterable/maplike/setlike declarations.
- `dialects/`: accepted nonstandard browser syntax, separate from ordinary examples.
- `invalid/`: intentionally broken syntax for error recovery testing.

## Manual checks

1. Cmd/Ctrl-click custom types in member declarations, return types, arguments,
   dictionary members, unions and generics. Check that they open the matching type.
2. Open Structure View and Go to Symbol for the collision fixture. Check member
   signatures and overloads; member and argument names should not offer Ctrl-click
   navigation to similarly named types.
3. Rename `SampleValue`. Its type references should update across files, while the
   operation, constant, argument and dictionary-member names stay unchanged.
4. Follow `SampleElement` to its parent, partial declaration and included mixins.
5. Navigate from `Exposed=Window`, each entry of `Exposed=(Window, Worker)`, and `*`.
6. Open quick documentation on `ReflectRange`, `CEReactions`, `Serializable`,
   `Exposed` and `AllowShared`; follow their specification links.
7. Edit the broken examples and check that later declarations remain recognisable.
8. Hover declarations and type references for signatures and comments. Use the
   exposure gutter icons to navigate between API declarations and their globals.
9. Navigate from `PutForwards=cssText` and `PutForwards=color`, or complete their
   values using attributes from `SampleStyleDeclaration` and its partial.
